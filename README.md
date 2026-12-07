# Request Desk

A small desktop HTTP client for inspecting the behavior of REST endpoints without installing a web development toolchain. Request headers and bodies remain editable while the response is presented in a separate, read-only workspace.

![Request Desk running against its local example](docs/media/screenshot.png)

## Why this exists

Backend development often requires inspecting the actual status code, headers and response payload instead of trusting a frontend's interpretation. Request Desk provides that feedback loop for local services and remote APIs. It is useful for diagnosing content-type mismatches, missing headers and unsuccessful requests before integrating an endpoint into another application.

The local example starts a real HTTP server on the loopback interface with an operating-system-assigned port. It does not call an external service or pretend to send a network request. The example JSON is illustrative; the HTTP exchange is real.

## Usage

Open `run.bat` on Windows or run `sh run.sh` on Linux/macOS using Java 17 or later. Select a method, enter an HTTP or HTTPS URL, supply headers as `Name: value` lines and enter a text body if needed. Send the request to inspect the response. Save response text to a new file if desired.

The local example button provides a safe endpoint for the first run. Stop the application to close its example server. Recompile using `build.bat` or `sh build.sh` with a JDK.

## Architecture

`Main` owns the Swing workspace, input snapshots, background tasks and session history. `Engine` owns request validation, HTTP transport, timing and bounded response collection. It contains no Swing dependencies.

The shared `HttpClient` reuses connections and applies the standard Java TLS validation. Redirects are deliberately not followed automatically. Only HTTP and HTTPS addresses without embedded user credentials are accepted. Custom headers are passed to the JDK's validation rules.

```java
b.method(method, bytes.length == 0
    ? HttpRequest.BodyPublishers.noBody()
    : HttpRequest.BodyPublishers.ofByteArray(bytes));
var pending = CLIENT.sendAsync(b.build(), info -> new Bounded());
```

The request is constructed from a snapshot of the fields, then executed off the event-dispatch thread. `Bounded` implements the reactive-streams body subscriber contract: each received buffer contributes at most the remaining preview allowance. Once the limit is exceeded, the subscription is cancelled and the preview is returned. This keeps response memory proportional to the preview limit instead of the total response size.

## Limits and behavior

- Request bodies and response previews are capped at 2 MiB of UTF-8 bytes.
- Connection timeout is 10 seconds; the asynchronous operation is awaited for at most 30 seconds.
- Response bodies are decoded as UTF-8 text, not as arbitrary binary downloads. The displayed byte count is the collected preview size; it is not an HTTP Content-Length measurement.
- Session history records the method, status and path in memory. No automatic credential or header persistence is implemented.
- Non-idempotent methods may modify the target system. Use only endpoints you are authorized to access. No automatic retries are implemented by the application.
- The application is a request inspector, not an API load tester, OAuth client or OpenAPI validator.

## Files

`src/main/java/Main.java` contains the UI and loopback example. `src/main/java/Engine.java` contains transport and the bounded body subscriber. `dist/app.jar` is the compiled Java 17 executable. `docs/media` contains a real running screenshot.

## Verification

A local server returned an HTTP 201 response to a POST containing `Olá`. The response body and custom header matched the request and expected values. A separate response exceeding the preview allowance was truncated, and a non-HTTP URI was rejected. The graphical example was run under Linux. Windows execution has not been verified.
