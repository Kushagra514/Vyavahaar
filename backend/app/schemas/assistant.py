from pydantic import BaseModel, Field, field_validator
from typing import Optional, Dict, Any, List, Literal

ALLOWED_TOOL_NAMES = (
    "events_list",
    "events_rsvp",
    "transport_book",
    "transport_status",
    "medicine_search",
    "call_caregiver",
    "sos_trigger",
)

AllowedToolName = Literal[
    "events_list",
    "events_rsvp",
    "transport_book",
    "transport_status",
    "medicine_search",
    "call_caregiver",
    "sos_trigger",
]


class VoiceCommandRequest(BaseModel):
    transcript: str = Field(..., min_length=1, json_schema_extra={"example": "Mujhe satsang dikhao"})
    detected_language: Optional[str] = "hi"
    context_screen: Optional[str] = "HOME"

    @field_validator("transcript")
    @classmethod
    def transcript_must_not_be_blank(cls, value: str) -> str:
        if not value or not value.strip():
            raise ValueError("Transcript must not be empty or whitespace only.")
        return value


class AllowlistedToolCall(BaseModel):
    tool_name: AllowedToolName
    parameters: Dict[str, Any] = {}
    requires_confirmation: bool = False
    confirmation_prompt: Optional[str] = None


class VoiceCommandResponse(BaseModel):
    recognized_text: str
    spoken_feedback: str  # Text to read aloud via TTS in user's language
    intent: str
    confidence: float
    tool_call: Optional[AllowlistedToolCall] = None
    needs_clarification: bool = False
    clarification_options: List[str] = []
