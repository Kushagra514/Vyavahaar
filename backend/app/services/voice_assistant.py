import re
from typing import Dict, Any, Optional
from app.schemas.assistant import (
    ALLOWED_TOOL_NAMES,
    AllowlistedToolCall,
    VoiceCommandResponse,
)


class VoiceAssistantService:
    """
    Multilingual deterministic NLU intent parser and seven-action allowlisted tool router
    tailored for Indian senior citizens speaking Hindi, English, or Hinglish.
    Note: Strictly supports Hindi and English; other languages are politely declined.
    """

    SUPPORTED_TOOLS = list(ALLOWED_TOOL_NAMES)

    def _validated_tool_call(
        self,
        tool_name: str,
        parameters: Optional[Dict[str, Any]] = None,
        requires_confirmation: bool = False,
        confirmation_prompt: Optional[str] = None,
    ) -> AllowlistedToolCall:
        if tool_name not in ALLOWED_TOOL_NAMES:
            raise ValueError(f"Tool '{tool_name}' is not in the seven-action allowlist.")
        return AllowlistedToolCall(
            tool_name=tool_name,
            parameters=parameters or {},
            requires_confirmation=requires_confirmation,
            confirmation_prompt=confirmation_prompt,
        )

    def _extract_event_category(self, text: str) -> str:
        if any(w in text for w in ["satsang", "kirtan", "bhajan", "bajan", "सत्संग", "कीर्तन", "भजन"]):
            return "Satsang"
        if any(w in text for w in ["yoga", "योग"]):
            return "Yoga"
        if any(w in text for w in ["walk", "walking", "tahalna", "टहलना", "सैर", "घूमना"]):
            return "Walking"
        if any(w in text for w in ["health", "camp", "स्वास्थ्य", "शिविर"]):
            return "HealthCamp"
        return "ALL"

    def process_command(
        self,
        transcript: str,
        detected_language: str = "hi",
        context_screen: str = "HOME",
    ) -> VoiceCommandResponse:
        raw_text = transcript.strip().lower()
        # Clean punctuation for token checks (keep Devanagari letters AND combining marks/matras)
        text = re.sub(r'[^\w\s\u0900-\u097F]', ' ', raw_text)
        tokens = text.split()

        if not tokens:
            return self._fallback_response(transcript)

        # 1. Emergency / SOS / 112 (Highest priority, immediate dispatch)
        if any(w in text for w in [
            "sos", "emergency", "bachao", "madad", "help", "112", "khatra", "sahayata", "danger", "police",
            "बचाओ", "मदद", "खतरा", "ख़तरा", "संकट", "आपात", "सहायता", "पुलिस", "डर", "बैचाओ"
        ]):
            return VoiceCommandResponse(
                recognized_text=transcript,
                spoken_feedback="Aapka SOS alert khola ja raha hai. Direct 112 call aur parivar ko sandesh taiyaar hai.",
                intent="sos_trigger",
                confidence=0.99,
                tool_call=self._validated_tool_call(
                    tool_name="sos_trigger",
                    parameters={"emergency_type": "GENERAL_SOS", "trigger_112": True},
                    requires_confirmation=False,
                ),
            )

        # 2. Unsupported Language Detection (Only Hindi, English, Hinglish supported)
        if any(w in text for w in [
            "kannada", "bengali", "marathi", "tamil", "telugu", "gujarati",
            "कन्नड़", "बंगाली", "मराठी", "तमिल", "तेलुगु", "गुजराती"
        ]):
            return VoiceCommandResponse(
                recognized_text=transcript,
                spoken_feedback="Kshama karein, awaz sahayata keval Hindi aur English mein uplabdh hai.",
                intent="unsupported_language",
                confidence=0.99,
                tool_call=None,
                needs_clarification=True,
                clarification_options=[
                    "Hindi mein baat karein",
                    "Speak in English",
                ],
            )

        # 3. Negation & Cancellation Handling (Evaluated BEFORE positive action keywords)
        negation_terms = [
            "mat karo", "mat karna", "mat book", "mat lagao", "mat bhejo",
            "rok do", "band karo", "cancel", "don't", "dont", "don t", "do not",
            "abort", "wapas", "ruk jao", "rehne do",
            "मत करो", "मत करना", "मत बुक", "रोक दो", "बंद करो",
            "रद्द", "वापस", "रुक जाओ", "रोको", "छोड़ दो",
        ]
        has_nahi = any(w in tokens for w in ["nahi", "na", "no", "नहीं", "ना", "नही"])
        is_negated = any(w in text for w in negation_terms) or (
            has_nahi and any(w in text for w in [
                "cab", "taxi", "gaadi", "ride", "book", "karo",
                "call", "cancel", "mat", "event", "satsang", "rsvp", "register",
                "कैब", "टैक्सी", "गाड़ी", "बुक", "कॉल", "मत", "सत्संग", "रजिस्टर",
            ])
        )

        if is_negated:
            if any(w in text for w in ["cab", "taxi", "gaadi", "ride", "auto", "टैक्सी", "कैब", "गाड़ी", "ऑटो", "रिक्शा", "सवारी"]):
                feedback = "Theek hai, cab booking radd kar di gayi hai."
            elif any(w in text for w in ["event", "satsang", "karyakram", "gathering", "rsvp", "सत्संग", "कीर्तन", "आयोजन", "कार्यक्रम", "समारोह", "सभा"]):
                feedback = "Theek hai, karyakram anurodh radd kar diya gaya hai."
            else:
                feedback = "Theek hai, karya radd kar diya gaya hai. Main aapki kya madad kar sakta hoon?"

            return VoiceCommandResponse(
                recognized_text=transcript,
                spoken_feedback=feedback,
                intent="cancelled",
                confidence=0.98,
                tool_call=None,
                needs_clarification=False,
            )

        # 4. Pure Rejection / Denial Responses (e.g. "nahi", "no")
        if has_nahi and len(tokens) <= 3:
            return VoiceCommandResponse(
                recognized_text=transcript,
                spoken_feedback="Theek hai, anurodh radd kar diya gaya hai.",
                intent="cancelled",
                confidence=0.98,
                tool_call=None,
                needs_clarification=False,
            )

        # 5. Standalone Confirmation Responses (Android handles pending confirmation locally; never emit unlisted tools)
        action_guard_words = [
            "cab", "ride", "taxi", "satsang", "event", "rsvp", "register", "join",
            "call", "prescription", "medicine", "dawai", "dawa", "status", "track",
            "सत्संग", "कैब", "टैक्सी", "गाड़ी", "रिक्शा", "ऑटो", "कॉल", "फोन",
            "पर्चा", "दवा", "दवाई", "रजिस्टर", "स्थिति", "स्टेटस",
        ]
        is_confirmation = (
            any(w in tokens for w in ["haan", "ha", "yes", "confirm", "हाँ", "हां", "पुष्टि"])
            or text.strip() in [
                "theek hai", "sahi hai", "kar do", "aage badho", "ok", "sure", "proceed",
                "ठीक है", "सही है", "शुरू करो", "बढ़ाओ",
            ]
        ) and not any(w in text for w in action_guard_words)

        if is_confirmation:
            return VoiceCommandResponse(
                recognized_text=transcript,
                spoken_feedback="Theek hai, anurodh ki pushti ho gayi hai.",
                intent="confirm_action",
                confidence=0.97,
                tool_call=None,
                needs_clarification=False,
            )

        # 6. Medicine Search / Prescription Information
        if any(w in text for w in [
            "prescription", "parchi", "dawai", "medicine", "tablet", "dawakhana",
            "pill", "syrup", "dawa", "paracetamol", "metformin", "dolo", "amlodipine", "capsule",
            "पर्चा", "पर्ची", "दवा", "दवाई", "गोली", "टैबलेट", "सिरप", "भेषज", "मेडिसिन",
        ]):
            is_scan = any(w in text for w in [
                "parchi", "prescription", "scan", "photo", "padh", "camera",
                "स्कैन", "तस्वीर", "पढ़ो", "पढ़ कर", "कैमरा", "पर्चा", "पर्ची",
            ])
            mode = "CAMERA_CAPTURE" if is_scan else "SEARCH"
            feedback = (
                "Prescription aur dawai ki jaankari ke liye screen khol rahe hain."
                if is_scan
                else "Dawai ki jaankari khoj rahe hain."
            )
            return VoiceCommandResponse(
                recognized_text=transcript,
                spoken_feedback=feedback,
                intent="medicine_search",
                confidence=0.94,
                tool_call=self._validated_tool_call(
                    tool_name="medicine_search",
                    parameters={"query": transcript.strip(), "mode": mode},
                    requires_confirmation=False,
                ),
            )

        # 7. Transport Status (Evaluated BEFORE transport_book so status queries never book a new ride)
        transport_words = [
            "cab", "taxi", "gaadi", "gadi", "auto", "ride", "rickshaw", "transport", "ambulance", "booking", "driver",
            "टैक्सी", "कैब", "गाड़ी", "ऑटो", "रिक्शा", "सवारी", "बुकिंग", "ड्राइवर", "एम्बुलेंस", "एम्बुलेन्स",
        ]
        status_words = [
            "status", "kahan hai", "kaha hai", "kahan tak", "pahunch", "pohoch", "track",
            "where is", "kitni der", "kab aayegi", "kab ayegi", "driver kaun", "driver name", "eta",
            "स्थिति", "स्टेटस", "कहाँ है", "कहा है", "कब आएगी", "कब पहुंचेगी", "पहुंच", "ट्रैक",
        ]
        if any(w in text for w in transport_words) and any(w in text for w in status_words):
            req_type = "AMBULANCE" if any(w in text for w in ["ambulance", "एम्बुलेंस", "एम्बुलेन्स"]) else "CAB"
            return VoiceCommandResponse(
                recognized_text=transcript,
                spoken_feedback="Aapki transport booking ki sthiti jaanch rahe hain.",
                intent="transport_status",
                confidence=0.96,
                tool_call=self._validated_tool_call(
                    tool_name="transport_status",
                    parameters={"request_type": req_type},
                    requires_confirmation=False,
                ),
            )

        # 8. Transport Booking — Ambulance (Immediate medical transport)
        if any(w in text for w in [
            "ambulance", "aspataal le jao", "hospital le jao",
            "एम्बुलेंस", "एम्बुलेन्स", "अस्पताल ले जाओ", "अस्पताल ले चलो", "अस्पताल ले",
        ]):
            return VoiceCommandResponse(
                recognized_text=transcript,
                spoken_feedback="Ambulance sahayata screen kholi ja rahi hai. 112 emergency dialing uplabdh hai.",
                intent="transport_book",
                confidence=0.98,
                tool_call=self._validated_tool_call(
                    tool_name="transport_book",
                    parameters={"request_type": "AMBULANCE", "immediate_dialer": True},
                    requires_confirmation=False,
                ),
            )

        # 9. Transport Booking — Cab / Taxi (Requires confirmation for elderly safety)
        if any(w in text for w in [
            "cab", "taxi", "gaadi", "gadi", "auto", "ride", "rickshaw",
            "टैक्सी", "कैब", "गाड़ी", "ऑटो", "रिक्शा", "सवारी",
        ]):
            dest = "Aas paas"
            if any(w in text for w in ["mandir", "temple", "मंदिर"]):
                dest = "Mandir"
            elif any(w in text for w in ["hospital", "doctor", "clinic", "अस्पताल", "डॉक्टर", "क्लिनिक"]):
                dest = "Doctor Clinic"
            elif any(w in text for w in ["market", "bazaar", "bazar", "dukaan", "बाज़ार", "बाजार", "दुकान", "मंडी"]):
                dest = "Bazaar"

            return VoiceCommandResponse(
                recognized_text=transcript,
                spoken_feedback=f"{dest} ke liye cab booking shuru kar rahe hain. Kripya pushti karein.",
                intent="transport_book",
                confidence=0.95,
                tool_call=self._validated_tool_call(
                    tool_name="transport_book",
                    parameters={"request_type": "CAB", "suggested_destination": dest},
                    requires_confirmation=True,
                    confirmation_prompt=f"Kya aap {dest} ke liye cab book karna chahte hain? Haan ya Na bole.",
                ),
            )

        # 10. Caregiver / Family Calling
        if any(w in text for w in [
            "call", "video call", "baat karni", "phone lagao", "bulao", "dial", "ring",
            "caregiver", "guardian", "parivaar", "parivar",
            "कॉल", "बात करनी", "फोन लगाओ", "बुलाओ", "डायल", "वीडियो कॉल", "मिलाओ", "परिवार",
        ]):
            is_video = "video" in text or "वीडियो" in text
            target = "Caregiver"
            if any(w in text for w in ["beta", "bete", "son", "बेटा", "बेटे"]):
                target = "Beta"
            elif any(w in text for w in ["beti", "daughter", "बेटी"]):
                target = "Beti"
            elif any(w in text for w in ["pota", "poti", "grandchild", "पोता", "पोती"]):
                target = "Pota"
            elif any(w in text for w in ["friend", "dost", "mitra", "दोस्त", "मित्र"]):
                target = "Dost"
            elif any(w in text for w in ["doctor", "dr", "डॉक्टर", "डा"]):
                target = "Doctor"

            feedback = f"{target} ko {'video call' if is_video else 'voice call'} lagane ke liye sampark khol rahe hain."
            return VoiceCommandResponse(
                recognized_text=transcript,
                spoken_feedback=feedback,
                intent="call_caregiver",
                confidence=0.94,
                tool_call=self._validated_tool_call(
                    tool_name="call_caregiver",
                    parameters={"target_name": target, "is_video": is_video},
                    requires_confirmation=False,
                ),
            )

        # 11. Events RSVP (Evaluated BEFORE events_list so register/join/RSVP commands trigger RSVP)
        rsvp_words = [
            "rsvp", "register", "registration", "join", "enroll", "attend", "sign up", "signup",
            "naam likh", "shamil", "bhaag lena", "bhag lena",
            "रजिस्टर", "पंजीकरण", "जॉइन", "शामिल", "नाम लिख", "भाग लेना",
        ]
        event_words = [
            "satsang", "kirtan", "event", "gathering", "yoga", "walk", "walking", "tahalna",
            "program", "samaroh", "bhajan", "bajan", "community", "karyakram", "camp",
            "सत्संग", "कीर्तन", "आयोजन", "कार्यक्रम", "समारोह", "भजन", "सभा", "योग", "टहलना", "सैर", "घूमना", "समुदाय", "शिविर",
        ]
        if any(w in text for w in rsvp_words) and (
            any(w in text for w in event_words) or any(w in text for w in ["rsvp", "पंजीकरण", "शामिल"])
        ):
            category = self._extract_event_category(text)
            label = category if category != "ALL" else "karyakram"
            return VoiceCommandResponse(
                recognized_text=transcript,
                spoken_feedback=f"{label} ke liye aapka RSVP darj kiya ja raha hai.",
                intent="events_rsvp",
                confidence=0.95,
                tool_call=self._validated_tool_call(
                    tool_name="events_rsvp",
                    parameters={"category": category, "action": "REGISTER"},
                    requires_confirmation=False,
                ),
            )

        # 12. Events List (Satsang / Yoga / Walking / HealthCamp / Community)
        if any(w in text for w in event_words):
            category = self._extract_event_category(text)
            category_text = f"{category} " if category != "ALL" else ""
            return VoiceCommandResponse(
                recognized_text=transcript,
                spoken_feedback=f"Aapke aas paas ke {category_text}karyakram dikhaye ja rahe hain.",
                intent="events_list",
                confidence=0.96,
                tool_call=self._validated_tool_call(
                    tool_name="events_list",
                    parameters={"category": category},
                    requires_confirmation=False,
                ),
            )

        # 13. Fallback / Out-of-scope Clarification (Never invent an action or arbitrary tool)
        return self._fallback_response(transcript)

    def _fallback_response(self, transcript: str) -> VoiceCommandResponse:
        return VoiceCommandResponse(
            recognized_text=transcript,
            spoken_feedback=(
                "Mujhe samajh nahi aaya. Kya aap Satsang events dekhna, RSVP karna, "
                "Cab book ya status dekhna, Dawai khojna, ya Parivaar ko call karna chahte hain?"
            ),
            intent="fallback_chat",
            confidence=0.35,
            tool_call=None,
            needs_clarification=True,
            clarification_options=[
                "Satsang aur events dekhein (Show events)",
                "Event mein RSVP karein (Join an event)",
                "Cab book karein (Book a cab)",
                "Cab status dekhein (Check transport status)",
                "Dawai ki jaankari khojein (Search medicine)",
                "Parivaar ko call karein (Call caregiver)",
                "Emergency SOS",
            ],
        )


voice_assistant_service = VoiceAssistantService()
