# Minh chứng chạy thực tế API SSE

Tài liệu này được cập nhật sau khi chạy `clean test` và gọi HTTP thật vào ứng dụng với profile
`demo`. Profile này dùng model xác định trước để không cần API key, nhưng toàn bộ WebFlux server,
controller, filter, dynamic options và SSE pipeline đều là mã production của project.

## 1. Môi trường

```text
Thời điểm: 2026-08-17 09:46–09:47 (Asia/Saigon)
OS: Windows
Java: 17.0.12 (runtime chạy Gradle/Spring Boot)
Gradle: 9.6.1
Spring Boot: 4.1.0
Spring AI: 2.0.0
```

## 2. Kết quả test tự động

```text
> Task :compileJava
> Task :processResources
> Task :classes
> Task :compileTestJava
> Task :testClasses
> Task :test

BUILD SUCCESSFUL in 38s
5 actionable tasks: 5 executed

Test suite: IncidentStreamControllerIntegrationTest
Tests: 3, Failures: 0, Errors: 0, Skipped: 0

- usesRequiredDefaultOptions(): PASS
- streamsSseAndForwardsDynamicOptions(): PASS
- rejectsInvalidDynamicOptionsBeforeCallingModel(): PASS
```

## 3. Lệnh gọi SSE thực tế

```powershell
curl.exe -N -i "http://localhost:8080/api/v1/incident/stream?rawMessage=Xe%20tai%20mat%20tin%20hieu%20GPS&temp=0.2&maxTokens=256"
```

## 4. HTTP response và các SSE event

```text
HTTP/1.1 200 OK
transfer-encoding: chunked
X-Accel-Buffering: no
Cache-Control: no-cache
Content-Type: text/event-stream;charset=UTF-8

data:Đã tiếp nhận sự cố.

data:Mức độ ưu tiên: cao.

data:Đề xuất: kiểm tra GPS, liên hệ tài xế

data:và điều phối xe thay thế ngay.
```

Bốn event được flush riêng, cách nhau khoảng 180 ms do model demo cấu hình
`delayElements(Duration.ofMillis(180))`. `curl -N` tắt client-side buffering để quan sát chunk
ngay khi server phát.

## 5. Log console của server

```text
2026-08-17T09:47:17.343+07:00  INFO ... NettyWebServer:
Netty started on port 8080 (http)

2026-08-17T09:47:22.048+07:00  INFO ... IncidentStreamController:
Start incident stream: messageLength=23, temperature=0.2, maxTokens=256

2026-08-17T09:47:22.048+07:00  INFO ... DemoStreamingChatModelConfiguration:
Demo model received request options: temperature=0.2, maxTokens=256

2026-08-17T09:47:22.801+07:00  INFO ... IncidentStreamController:
Incident stream completed
```

## 6. Tiêu chí đã chứng minh

- [x] Endpoint trả HTTP 200 và `Content-Type: text/event-stream`.
- [x] Có header `X-Accel-Buffering: no`.
- [x] Các event `data:` đến theo từng chunk, không bị gom ở cuối.
- [x] Log model nhận đúng `temperature=0.2` và `maxTokens=256`.
- [x] Test tích hợp xác nhận giá trị mặc định `0.5` và `1000`.

## 7. Phạm vi của minh chứng

Minh chứng trên xác nhận đường truyền HTTP/SSE và request-scoped options chạy end-to-end. Model
demo không gọi OpenAI và không chứng minh credential/rate-limit của tài khoản OpenAI. Để kiểm
tra provider thật, chạy profile mặc định với `OPENAI_API_KEY` rồi dùng cùng lệnh `curl`; controller
và endpoint không thay đổi.
