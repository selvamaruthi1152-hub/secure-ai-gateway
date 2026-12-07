from fastapi import FastAPI, HTTPException
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse

from app.middleware import RequestContextMiddleware
from app.schemas import GatewayRequest


app = FastAPI(
    title="Secure AI Gateway",
    description="Multi-Tenant AI Agent and High-Concurrency API Gateway",
    version="1.0.0"
)

app.add_middleware(RequestContextMiddleware)


@app.exception_handler(RequestValidationError)
async def validation_exception_handler(request, exc):

    return JSONResponse(
        status_code=422,
        content={
            "error": {
                "code": "INVALID_REQUEST",
                "message": "The request does not match the gateway schema.",
                "details": exc.errors()
            }
        }
    )


@app.exception_handler(HTTPException)
async def http_exception_handler(request, exc):

    return JSONResponse(
        status_code=exc.status_code,
        content={
            "error": {
                "code": "GATEWAY_ERROR",
                "message": exc.detail
            }
        },
        headers=exc.headers
    )


@app.exception_handler(Exception)
async def general_exception_handler(request, exc):

    return JSONResponse(
        status_code=500,
        content={
            "error": {
                "code": "INTERNAL_SERVER_ERROR",
                "message": "An unexpected gateway error occurred."
            }
        }
    )


@app.get("/")
async def root():

    return {
        "project": "Secure AI Gateway",
        "status": "running",
        "version": "1.0.0"
    }


@app.get("/health")
async def health():

    return {
        "status": "healthy",
        "service": "gateway"
    }


@app.post("/v1/chat/completions")
async def chat_completions(payload: GatewayRequest):

    raise HTTPException(
        status_code=501,
        detail="AI provider integration is not implemented yet."
    )
