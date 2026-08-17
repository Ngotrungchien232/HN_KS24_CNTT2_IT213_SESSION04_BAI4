# Incident Stream WebFlux – Dynamic ChatOptions

Project Gradle độc lập minh họa API Spring WebFlux truyền token LLM theo thời gian thực bằng SSE,
đồng thời ghi đè `temperature` và `maxTokens` cho từng request bằng `OpenAiChatOptions`.

## Công nghệ

- Java 17
- Gradle Wrapper
- Spring Boot 4.1.0
- Spring WebFlux (Reactor Netty)
- Spring AI 2.0.0 + OpenAI

## Chạy với OpenAI

PowerShell:

```powershell
$env:OPENAI_API_KEY = "sk-..."
$env:OPENAI_MODEL = "gpt-4o-mini"
./gradlew.bat bootRun
```

Gọi API từ terminal khác:

```powershell
curl.exe -N -i "http://localhost:8080/api/v1/incident/stream?rawMessage=Xe%20tai%20mat%20tin%20hieu%20GPS&temp=0.2&maxTokens=256"
```

> Lưu ý: một số reasoning model không hỗ trợ `temperature`. Dùng model tương thích như
> `gpt-4o-mini`, hoặc thay `OpenAiChatOptions` bằng `ChatOptions` phù hợp model đang active.

## Chạy demo SSE không cần API key

```powershell
./gradlew.bat bootRun --args="--spring.profiles.active=demo"
```

Profile `demo` chỉ thay model bên ngoài bằng model xác định trước; HTTP server, controller,
WebFilter, Reactor pipeline và định dạng SSE vẫn chạy thật để kiểm tra end-to-end.

## API

`GET /api/v1/incident/stream`

| Request param | Bắt buộc | Mặc định | Ràng buộc |
|---|---:|---:|---|
| `rawMessage` | Có | — | Không được rỗng |
| `temp` | Không | `0.5` | `0.0..2.0` |
| `maxTokens` | Không | `1000` | `1..128000` |

Response có `Content-Type: text/event-stream`, `X-Accel-Buffering: no` và
`Cache-Control: no-cache`.

## Kiểm thử

```powershell
./gradlew.bat clean test
```

## Tài liệu bài tập

- [So sánh chuyên sâu WebFlux và Web MVC](docs/SO_SANH_WEBFLUX_VA_WEBMVC.md)
- [Minh chứng chạy thực tế](docs/MINH_CHUNG_CHAY_THUC_TE.md)

## Tài liệu tham khảo chính thức

- [Spring AI OpenAI Chat – Runtime Options](https://docs.spring.io/spring-ai/reference/api/chat/openai-chat.html#_runtime_options)
- [Spring AI StreamingChatModel API](https://docs.spring.io/spring-ai/docs/current/api/org/springframework/ai/chat/model/StreamingChatModel.html)
- [Spring WebFlux controller return values và SSE](https://docs.spring.io/spring-framework/reference/web/webflux/controller/ann-methods/return-types.html)
