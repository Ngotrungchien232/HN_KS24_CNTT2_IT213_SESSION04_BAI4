# So sánh hiệu năng Spring WebFlux và Spring Web MVC khi streaming token LLM

## 1. Tóm tắt kết luận

Với bài toán giữ nhiều kết nối SSE lâu và phần lớn thời gian chỉ chờ token từ nhà cung cấp
LLM, WebFlux thường sử dụng thread hiệu quả hơn Web MVC. WebFlux không làm mô hình trả lời
nhanh hơn; lợi ích chính là tăng số kết nối đồng thời trên cùng tài nguyên và giảm chi phí
thread bị giữ trong thời gian chờ I/O.

Web MVC vẫn hợp lý khi tải đồng thời thấp, hệ thống phụ thuộc nhiều thư viện blocking hoặc
đội ngũ cần mô hình lập trình imperative đơn giản. Chọn WebFlux chỉ có ý nghĩa khi toàn bộ
đường đi quan trọng (HTTP client đến LLM, controller, filter và downstream) là non-blocking.

## 2. Mô hình xử lý request

### Spring Web MVC

Mặc định, mỗi request được một thread của servlet container xử lý. Với lời gọi đồng bộ đến
LLM, thread này bị giữ trong thời gian chờ kết nối, time-to-first-token và các token tiếp theo.
Nếu một lượt phân tích kéo dài 20 giây và có 500 kết nối đồng thời, hệ thống có thể cần một
thread pool rất lớn hoặc phải xếp hàng request. Mỗi thread còn có stack memory và chi phí
context switching.

Spring MVC có hỗ trợ async response và SSE (`SseEmitter`), nên không phải mọi triển khai MVC
đều giữ nguyên một request thread trong suốt phiên. Tuy nhiên, ứng dụng thường vẫn cần executor
riêng cho công việc blocking và việc phát từng token có thể làm tăng số lần chuyển giao giữa
executor, servlet async context và socket writer.

### Spring WebFlux

WebFlux trên Reactor Netty dùng một số lượng nhỏ event-loop thread để quản lý nhiều socket.
Khi đang chờ LLM gửi chunk tiếp theo, không có thread riêng bị khóa cho request đó. Token đến
sẽ kích hoạt signal trong `Flux`, được ghi và flush theo media type `text/event-stream`.

Backpressure là một phần của chuỗi Reactive Streams: consumer chậm không buộc ứng dụng sinh
và giữ vô hạn phần tử. Dù vậy, cần lưu ý API LLM qua HTTP có thể chỉ hỗ trợ kiểm soát luồng ở
mức TCP; backpressure không thể bắt nhà cung cấp "sinh token chậm lại" một cách tuyệt đối.

## 3. So sánh theo tiêu chí

| Tiêu chí | WebFlux + SSE | Web MVC đồng bộ |
|---|---|---|
| Thread cho request đang chờ I/O | Không giữ một thread riêng | Thường giữ một servlet thread |
| Khả năng chịu nhiều kết nối lâu | Tốt nếu pipeline non-blocking | Bị giới hạn sớm bởi thread pool |
| Time-to-first-token | Gần tương đương nếu cùng model/network | Gần tương đương; model quyết định chính |
| Bộ nhớ | Ít thread stack hơn; có overhead Reactor | Nhiều thread stack hơn khi concurrency cao |
| Context switching | Thường thấp hơn ở tải I/O cao | Tăng khi pool lớn hoặc dùng nhiều executor |
| Backpressure | Có trong pipeline `Flux` | Phải kiểm soát thủ công nhiều hơn |
| Debug và stack trace | Khó hơn, cần hiểu reactive chain | Trực quan hơn với luồng imperative |
| Thư viện blocking | Phải cô lập khỏi event loop | Dùng tự nhiên hơn |
| CPU-bound workload | Không tự nhanh hơn | Không tự nhanh hơn |

## 4. Phân tích Thread Pool và tài nguyên

Giả sử có `C` phiên SSE đồng thời, thời lượng trung bình `T`, và mỗi token chỉ cần một lượng CPU
rất nhỏ. Trong MVC đồng bộ, số thread cần thiết tiến gần `C` nếu mỗi request giữ thread suốt
phiên. Khi `C` vượt `maxThreads`, request mới chờ trong accept queue; latency tăng mạnh và có
thể dẫn đến timeout.

Với WebFlux, số event-loop thread thường tỷ lệ với số lõi CPU thay vì số kết nối. Vì phần lớn
`T` là thời gian chờ mạng, một event loop có thể phục vụ nhiều kết nối. Bộ nhớ tiết kiệm chủ yếu
đến từ việc không cần hàng trăm/hàng nghìn thread stack. Hệ thống vẫn tiêu tốn bộ nhớ cho TCP
connection, TLS state, Reactor subscription, buffer và metadata của từng request; WebFlux không
làm chi phí mỗi connection bằng 0.

Nếu gọi JDBC blocking, dùng SDK LLM blocking, đọc file lớn hoặc chạy tác vụ CPU lâu ngay trên
event loop, chỉ một thao tác chậm có thể làm trễ nhiều kết nối. Khi buộc phải dùng blocking API,
cần chuyển phần đó sang bounded scheduler, nhưng lúc ấy hệ thống lại phải quản lý thread pool
và mất một phần lợi thế của WebFlux.

## 5. Streaming, buffering và độ trễ cảm nhận

Để người dùng thấy token ngay khi đến, cả chuỗi phải cho phép flush từng phần:

1. Model/provider phải hỗ trợ streaming.
2. Spring AI trả `Flux<ChatResponse>` thay vì gom toàn bộ câu trả lời.
3. Controller khai báo `text/event-stream`.
4. Reverse proxy không buffer; project đặt `X-Accel-Buffering: no`.
5. Client phải đọc incremental stream, ví dụ `curl -N` hoặc `EventSource`.

Thiếu bất kỳ mắt xích nào có thể khiến backend "stream" nhưng giao diện vẫn nhận một cục ở cuối.
`X-Accel-Buffering: no` là hướng dẫn cho Nginx theo từng response; cấu hình proxy ở môi trường
triển khai vẫn cần được kiểm tra, cùng với timeout cho các kết nối lâu.

## 6. Dynamic ChatOptions và ảnh hưởng hiệu năng

`temperature` chủ yếu thay đổi phân phối lấy mẫu, không phải cơ chế concurrency. `maxTokens`
ảnh hưởng trực tiếp đến thời gian tối đa của phiên, chi phí nhà cung cấp và số connection sống
lâu. Giới hạn giá trị ở biên API giúp tránh request vô tình chiếm tài nguyên quá lâu.

Trong project này, `OpenAiChatOptions` được tạo mới trong `Flux.defer` cho mỗi subscription.
Không sửa một object options dùng chung, vì request đồng thời có thể làm rò cấu hình giữa người
dùng. Options được gắn vào `Prompt`, ghi đè cấu hình mặc định ở đúng phạm vi request.

## 7. Khi nào nên chọn giải pháp nào?

Chọn WebFlux khi:

- Có nhiều phiên SSE/WebSocket/long-polling đồng thời.
- Luồng gọi LLM dùng client streaming non-blocking.
- Cần kiểm soát hủy request và backpressure theo reactive pipeline.
- Đội ngũ có khả năng quan sát và debug Reactor.

Chọn Web MVC khi:

- Concurrency thấp hoặc thời gian response ngắn.
- Phần lớn dependency là blocking (JDBC, SDK cũ, I/O đồng bộ).
- Sự đơn giản vận hành quan trọng hơn mật độ kết nối.
- Hệ thống đã dùng virtual threads và đã đo benchmark cho thấy đủ đáp ứng. Virtual threads giảm
  chi phí chờ I/O của MVC, nhưng không tự cung cấp toàn bộ semantics của `Flux`/backpressure.

## 8. Cách benchmark công bằng

Không nên kết luận chỉ từ một request. Benchmark cần cố định model, prompt, `maxTokens`, network
và proxy; sau đó tăng số kết nối SSE đồng thời. Theo dõi p50/p95/p99 time-to-first-token, thời
gian hoàn tất, RSS/heap, số live threads, CPU, GC pause, connection errors và token throughput.
Kết quả phải lấy sau warm-up và tách riêng giới hạn rate-limit của nhà cung cấp LLM khỏi giới
hạn của ứng dụng.

## 9. Kết luận

Đối với trung tâm điều hành Logistics cần nhiều luồng phân tích dài và giao diện không bị đơ,
WebFlux + SSE là lựa chọn phù hợp. Nó tối ưu việc chờ I/O và mật độ kết nối, không tối ưu tốc độ
suy luận của LLM. Hiệu quả chỉ được giữ khi pipeline non-blocking end-to-end và proxy thực sự
không buffer.

## Tài liệu chính thức

- [Spring Framework – WebFlux](https://docs.spring.io/spring-framework/reference/web/webflux.html)
- [Spring Framework – WebFlux return values và SSE](https://docs.spring.io/spring-framework/reference/web/webflux/controller/ann-methods/return-types.html)
- [Spring AI – ChatClient streaming](https://docs.spring.io/spring-ai/reference/api/chatclient.html#_streaming_responses)
- [Spring AI – OpenAI runtime options](https://docs.spring.io/spring-ai/reference/api/chat/openai-chat.html#_runtime_options)
