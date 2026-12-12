import pytest
from pydantic import ValidationError
from fastapi.testclient import TestClient
from app.main import app
from app.db_init import init_db
from app.schemas.assistant import ALLOWED_TOOL_NAMES, AllowlistedToolCall
from app.services.voice_assistant import voice_assistant_service

client = TestClient(app)


@pytest.fixture(scope="session", autouse=True)
def setup_database():
    init_db()


@pytest.fixture
def auth_header():
    resp = client.post(
        "/api/v1/auth/verify-otp",
        json={"phone_number": "+919876543210", "otp_code": "123456"},
    )
    assert resp.status_code == 200
    token = resp.json()["access_token"]
    return {"Authorization": f"Bearer {token}"}


def test_supported_tools_endpoint_returns_exact_seven_actions():
    resp = client.get("/api/v1/assistant/supported-tools")
    assert resp.status_code == 200
    assert resp.json() == list(ALLOWED_TOOL_NAMES)
    assert len(resp.json()) == 7


def test_arbitrary_tool_name_rejected_by_allowlist_validation():
    with pytest.raises(ValidationError):
        AllowlistedToolCall(tool_name="arbitrary_unlisted_tool")

    with pytest.raises(ValidationError):
        AllowlistedToolCall(tool_name="navigate_to_screen")

    with pytest.raises(ValueError):
        voice_assistant_service._validated_tool_call("delete_database")


def test_blank_transcript_rejected(auth_header):
    resp_empty = client.post(
        "/api/v1/assistant/process-command",
        headers=auth_header,
        json={"transcript": ""},
    )
    assert resp_empty.status_code == 422

    resp_spaces = client.post(
        "/api/v1/assistant/process-command",
        headers=auth_header,
        json={"transcript": "    "},
    )
    assert resp_spaces.status_code == 422


def test_voice_events_list_hindi_english_hinglish(auth_header):
    # Hindi (Devanagari)
    resp_hi = client.post(
        "/api/v1/assistant/process-command",
        headers=auth_header,
        json={"transcript": "मुझे आज के सत्संग दिखाओ", "detected_language": "hi-IN"},
    )
    assert resp_hi.status_code == 200
    data_hi = resp_hi.json()
    assert data_hi["tool_call"]["tool_name"] == "events_list"
    assert data_hi["tool_call"]["parameters"]["category"] == "Satsang"
    assert data_hi["tool_call"]["requires_confirmation"] is False

    # English
    resp_en = client.post(
        "/api/v1/assistant/process-command",
        headers=auth_header,
        json={"transcript": "Show me yoga and community events", "detected_language": "en-IN"},
    )
    assert resp_en.status_code == 200
    data_en = resp_en.json()
    assert data_en["tool_call"]["tool_name"] == "events_list"
    assert data_en["tool_call"]["parameters"]["category"] == "Yoga"

    # Hinglish
    resp_hinglish = client.post(
        "/api/v1/assistant/process-command",
        headers=auth_header,
        json={"transcript": "Mujhe aaj ke satsang aur kirtan dikhao"},
    )
    assert resp_hinglish.status_code == 200
    data_hinglish = resp_hinglish.json()
    assert data_hinglish["tool_call"]["tool_name"] == "events_list"
    assert data_hinglish["tool_call"]["parameters"]["category"] == "Satsang"


@pytest.mark.parametrize("rsvp_text,expected_category", [
    ("Satsang mein register karo", "Satsang"),
    ("RSVP for yoga event", "Yoga"),
    ("सत्संग में शामिल होना है", "Satsang"),
])
def test_voice_events_rsvp(auth_header, rsvp_text, expected_category):
    resp = client.post(
        "/api/v1/assistant/process-command",
        headers=auth_header,
        json={"transcript": rsvp_text},
    )
    assert resp.status_code == 200
    data = resp.json()
    assert data["intent"] == "events_rsvp"
    assert data["tool_call"]["tool_name"] == "events_rsvp"
    assert data["tool_call"]["parameters"]["category"] == expected_category
    assert data["tool_call"]["requires_confirmation"] is False


def test_voice_cab_booking_requires_confirmation(auth_header):
    resp = client.post(
        "/api/v1/assistant/process-command",
        headers=auth_header,
        json={"transcript": "Mandir jane ke liye ek cab book karo"},
    )
    assert resp.status_code == 200
    data = resp.json()
    assert data["intent"] == "transport_book"
    assert data["tool_call"]["tool_name"] == "transport_book"
    assert data["tool_call"]["requires_confirmation"] is True
    assert data["tool_call"]["parameters"]["request_type"] == "CAB"
    assert data["tool_call"]["parameters"]["suggested_destination"] == "Mandir"
    assert data["tool_call"]["confirmation_prompt"] is not None


@pytest.mark.parametrize("status_text", [
    "Meri cab ka status kya hai",
    "Where is my cab",
    "मेरी कैब कहाँ है",
    "Check my transport status",
])
def test_voice_transport_status(auth_header, status_text):
    resp = client.post(
        "/api/v1/assistant/process-command",
        headers=auth_header,
        json={"transcript": status_text},
    )
    assert resp.status_code == 200
    data = resp.json()
    assert data["intent"] == "transport_status"
    assert data["tool_call"]["tool_name"] == "transport_status"
    assert data["tool_call"]["requires_confirmation"] is False


def test_voice_medicine_search(auth_header):
    resp_med = client.post(
        "/api/v1/assistant/process-command",
        headers=auth_header,
        json={"transcript": "Paracetamol dawai ki jankaari do"},
    )
    assert resp_med.status_code == 200
    data_med = resp_med.json()
    assert data_med["intent"] == "medicine_search"
    assert data_med["tool_call"]["tool_name"] == "medicine_search"
    assert data_med["tool_call"]["requires_confirmation"] is False

    resp_rx = client.post(
        "/api/v1/assistant/process-command",
        headers=auth_header,
        json={"transcript": "Doctor ki prescription parchi scan karo"},
    )
    assert resp_rx.status_code == 200
    assert resp_rx.json()["tool_call"]["tool_name"] == "medicine_search"


def test_voice_call_caregiver(auth_header):
    resp = client.post(
        "/api/v1/assistant/process-command",
        headers=auth_header,
        json={"transcript": "Bete ko video call lagao"},
    )
    assert resp.status_code == 200
    data = resp.json()
    assert data["intent"] == "call_caregiver"
    assert data["tool_call"]["tool_name"] == "call_caregiver"
    assert data["tool_call"]["parameters"]["target_name"] == "Beta"
    assert data["tool_call"]["parameters"]["is_video"] is True


def test_voice_sos_trigger_hindi_and_english(auth_header):
    resp_hi = client.post(
        "/api/v1/assistant/process-command",
        headers=auth_header,
        json={"transcript": "Bachao, emergency hai, madad karo"},
    )
    assert resp_hi.status_code == 200
    data_hi = resp_hi.json()
    assert data_hi["intent"] == "sos_trigger"
    assert data_hi["tool_call"]["tool_name"] == "sos_trigger"
    assert data_hi["tool_call"]["requires_confirmation"] is False
    assert data_hi["confidence"] > 0.95

    resp_en = client.post(
        "/api/v1/assistant/process-command",
        headers=auth_header,
        json={"transcript": "Help me, this is an emergency, call police"},
    )
    assert resp_en.status_code == 200
    data_en = resp_en.json()
    assert data_en["intent"] == "sos_trigger"
    assert data_en["tool_call"]["tool_name"] == "sos_trigger"


@pytest.mark.parametrize("negated_text", [
    "Cab book mat karo",
    "Don't book the cab, cancel it",
    "कैब बुक मत करो",
    "Nahi, ruk jao",
])
def test_voice_negated_booking_does_not_execute_tool(auth_header, negated_text):
    resp = client.post(
        "/api/v1/assistant/process-command",
        headers=auth_header,
        json={"transcript": negated_text},
    )
    assert resp.status_code == 200
    data = resp.json()
    assert data["intent"] == "cancelled"
    assert data["tool_call"] is None


def test_voice_affirmative_confirmation_emits_no_unlisted_tool(auth_header):
    resp = client.post(
        "/api/v1/assistant/process-command",
        headers=auth_header,
        json={"transcript": "Haan, confirm kar do"},
    )
    assert resp.status_code == 200
    data = resp.json()
    assert data["intent"] == "confirm_action"
    assert data["tool_call"] is None


@pytest.mark.parametrize("unsupported_text", [
    "Kannada bhasha mein bolo",
    "Bengali te bolun",
    "Tamil bhashaiyil pesavum",
])
def test_voice_unsupported_language_rejection(auth_header, unsupported_text):
    resp = client.post(
        "/api/v1/assistant/process-command",
        headers=auth_header,
        json={"transcript": unsupported_text},
    )
    assert resp.status_code == 200
    data = resp.json()
    assert data["intent"] == "unsupported_language"
    assert data["tool_call"] is None
    assert data["needs_clarification"] is True
    assert "Hindi aur English" in data["spoken_feedback"]


def test_voice_unknown_request_returns_fallback_chat(auth_header):
    resp = client.post(
        "/api/v1/assistant/process-command",
        headers=auth_header,
        json={"transcript": "Random gibberish blablabla qwerty"},
    )
    assert resp.status_code == 200
    data = resp.json()
    assert data["intent"] == "fallback_chat"
    assert data["tool_call"] is None
    assert data["needs_clarification"] is True
    assert len(data["clarification_options"]) > 0
