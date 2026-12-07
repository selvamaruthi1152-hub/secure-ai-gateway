import time
import uuid


class RequestContextMiddleware:
    """
    Generates a unique request ID and tracks request processing time.
    """

    def __init__(self, app):
        self.app = app

    async def __call__(self, scope, receive, send):

        if scope["type"] != "http":
            await self.app(scope, receive, send)
            return

        request_id = str(uuid.uuid4())
        start_time = time.perf_counter()

        async def send_with_headers(message):

            if message["type"] == "http.response.start":

                process_time = time.perf_counter() - start_time

                headers = list(message.get("headers", []))

                headers.append((
                    b"x-request-id",
                    request_id.encode()
                ))

                headers.append((
                    b"x-process-time",
                    f"{process_time:.6f}".encode()
                ))

                message["headers"] = headers

            await send(message)

        await self.app(scope, receive, send_with_headers)
