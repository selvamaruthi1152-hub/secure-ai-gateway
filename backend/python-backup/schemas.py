from typing import Literal
from pydantic import BaseModel, Field, ConfigDict


class Message(BaseModel):
    model_config = ConfigDict(extra="forbid")

    role: Literal["system", "user", "assistant"]
    content: str = Field(min_length=1, max_length=32000)


class GatewayRequest(BaseModel):
    model_config = ConfigDict(extra="forbid")

    model: str = Field(min_length=1, max_length=100)

    messages: list[Message] = Field(
        min_length=1,
        max_length=100
    )

    max_tokens: int = Field(
        default=1000,
        ge=1,
        le=8192
    )
