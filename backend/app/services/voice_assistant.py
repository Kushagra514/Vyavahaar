import re
from typing import Dict, Any, Optional, Tuple, List
from app.schemas.assistant import VoiceCommandResponse, AllowlistedToolCall

class VoiceAssistantService:
    """
    Multilingual NLU intent parser and allowlisted tool router
    tailored for Indian senior citizens speaking Hindi, English, or Hinglish.
    Note: Strictly supports Hindi and English; other languages are politely declined.
    """

    SUPPORTED_TOOLS = [
        "navigate_to_screen",
        "find_contact",
        "start_call",
        "search_events",
        "join_event",
        "request_ride",
        "schedule_appointment",
        "scan_prescription",
        "search_medicine_information",
        "change_accessibility_settings",
        "send_sos_alert"
    ]

    _HINGLISH_MARKERS = {
        "mujhe", "muje", "dikhao", "kar", "karo", "kardo", "karna", "lagao", "bachao", "madad",
        "sahayata", "dawai", "dawa", "parchi", "aaj", "kahan", "kaha", "batao", "nahi",
        "nahin", "haan", "mat", "chalo", "jao", "mera", "meri", "mere", "aap", "kya",
        "hai", "hain", "ke", "liye", "ko", "mein", "bada", "chhota", "bhasha", "beta",
        "bete", "beti", "pota", "poti", "dost", "mandir", "bazaar", "bazar", "gaadi",
        "gadi", "aspataal", "tahalna", "karyakram", "jankaari", "jaankari", "padh",
        "rok", "ruk", "band", "radd", "theek", "thik", "sahi", "aage", "badho", "bulao",
        "baat", "karni", "ek", "jane", "jaane", "akshar", "raat", "din", "rehne", "wapas",
        "dena", "dijiye", "chahiye", "paas"
    }

    _ENGLISH_MARKERS = {
        "show", "me", "today", "todays", "events", "event", "find", "book", "a", "the",
        "please", "call", "my", "help", "emergency", "police", "search", "medicine",
        "prescription", "scan", "doctor", "appointment", "settings", "language", "text",
        "size", "font", "larger", "smaller", "dark", "light", "mode", "theme", "dont",
        "don", "not", "cancel", "yes", "no", "confirm", "community", "nearby",
        "open", "take", "to", "hospital", "temple", "market", "daughter", "son", "friend",
        "this", "is", "an", "and", "for", "of", "information", "about", "what", "where"
    }

    def _is_english_utterance(self, transcript: str, text: str, tokens: List[str], detected_language: str) -> bool:
        # Devanagari script always responds in Hindi
        if re.search(r'[\u0900-\u097F]', transcript):
            return False

        token_set = set(tokens)
        hinglish_hits = len(token_set & self._HINGLISH_MARKERS)
        english_hits = len(token_set & self._ENGLISH_MARKERS)

        if hinglish_hits > 0:
            return False
        if english_hits > 0:
            return True

        return (detected_language or "").lower().startswith("en")

    def process_command(self, transcript: str, detected_language: str = "hi") -> VoiceCommandResponse:
        raw_text = transcript.strip().lower()
        # Clean punctuation for token checks (keep Devanagari letters AND combining marks/matras)
        text = re.sub(r'[^\w\s\u0900-\u097F]', ' ', raw_text)
        tokens = text.split()
        is_en = self._is_english_utterance(transcript, text, tokens, detected_language)

        # 1. Emergency / SOS / 112 (Highest priority, immediate dispatch)
        if any(w in text for w in [
            "sos", "emergency", "bachao", "madad", "help", "112", "khatra", "sahayata", "danger", "police",
            "बचाओ", "मदद", "खतरा", "ख़तरा", "संकट", "आपात", "सहायता", "पुलिस", "डर", "बैचाओ"
        ]):
            feedback = (
                "Opening your SOS alert. Direct 112 call and family alert are ready."
                if is_en
                else "Aapka SOS alert khola ja raha hai. Direct 112 call aur parivar ko sandesh taiyaar hai."
            )
            return VoiceCommandResponse(
                recognized_text=transcript,
                spoken_feedback=feedback,
                intent="send_sos_alert",
                confidence=0.99,
                tool_call=AllowlistedToolCall(
                    tool_name="send_sos_alert",
                    parameters={"emergency_type": "GENERAL_SOS", "trigger_112": True},
                    requires_confirmation=False
                )
            )

        # 2. Unsupported Language Detection (e.g. Kannada requested)
        if any(w in text for w in ["kannada", "bengali", "marathi", "tamil", "telugu", "gujarati", "कन्नड़", "बंगाली", "मराठी", "तमिल", "तेलुगु", "गुजराती"]):
            return VoiceCommandResponse(
                recognized_text=transcript,
                spoken_feedback="Kshama karein, awaz sahayata keval Hindi aur English mein uplabdh hai.",
                intent="unsupported_language",
                confidence=0.99,
                tool_call=None,
                needs_clarification=True,
                clarification_options=[
                    "Hindi mein baat karein",
                    "Speak in English"
                ]
            )

        # 3. Negation & Cancellation Handling (Evaluated BEFORE positive action keywords)
        negation_terms = [
            "mat karo", "mat karna", "mat book", "mat lagao", "mat bhejo",
            "rok do", "band karo", "cancel", "don't", "dont", "don t", "do not",
            "abort", "wapas", "ruk jao", "rehne do",
            "मत करो", "मत करना", "मत बुक", "रोक दो", "बंद करो",
            "रद्द", "वापस", "रुक जाओ", "रोको", "छोड़ दो"
        ]
        has_nahi = any(w in tokens for w in ["nahi", "na", "no", "नहीं", "ना", "नही"])
        is_negated = any(w in text for w in negation_terms) or (
            has_nahi and any(w in text for w in [
                "cab", "taxi", "gaadi", "ride", "book", "karo",
                "call", "cancel", "mat", "event", "satsang",
                "कैब", "टैक्सी", "गाड़ी", "बुक", "कॉल", "मत"
            ])
        )

        if is_negated:
            if any(w in text for w in ["cab", "taxi", "gaadi", "ride", "auto", "टैक्सी", "कैब", "गाड़ी", "ऑटो", "रिक्शा", "सवारी"]):
                feedback = (
                    "Okay, the cab booking has been cancelled."
                    if is_en
                    else "Theek hai, cab booking radd kar di gayi hai."
                )
            elif any(w in text for w in ["event", "satsang", "karyakram", "gathering", "सत्संग", "कीर्तन", "आयोजन", "कार्यक्रम", "समारोह", "सभा"]):
                feedback = (
                    "Okay, I have closed the event request."
                    if is_en
                    else "Theek hai, karyakram band kar diya gaya hai."
                )
            else:
                feedback = (
                    "Okay, I have cancelled that action. How else can I help you?"
                    if is_en
                    else "Thik hai, karya radd kar diya gaya hai. Main aapki kya madad kar sakta hoon?"
                )
            return VoiceCommandResponse(
                recognized_text=transcript,
                spoken_feedback=feedback,
                intent="cancelled",
                confidence=0.98,
                tool_call=AllowlistedToolCall(
                    tool_name="navigate_to_screen",
                    parameters={"screen": "HOME"},
                    requires_confirmation=False
                )
            )

        # 4. Pure Rejection / Denial Responses (e.g. "nahi", "no")
        if has_nahi and len(tokens) <= 3:
            feedback = (
                "Okay, the request has been cancelled."
                if is_en
                else "Theek hai, anurodh radd kar diya gaya hai."
            )
            return VoiceCommandResponse(
                recognized_text=transcript,
                spoken_feedback=feedback,
                intent="cancelled",
                confidence=0.98,
                tool_call=AllowlistedToolCall(
                    tool_name="navigate_to_screen",
                    parameters={"screen": "HOME"},
                    requires_confirmation=False
                )
            )

        # 5. Confirmation Responses (e.g. "haan", "yes", "confirm", "theek hai")
        is_confirmation = (
            any(w in tokens for w in ["haan", "ha", "yes", "confirm", "हाँ", "हां", "पुष्टि"]) or
            text in ["theek hai", "sahi hai", "kar do", "aage badho", "ok", "sure", "proceed", "ठीक है", "सही है", "शुरू करो", "बढ़ाओ"]
        ) and not any(w in text for w in ["cab", "ride", "taxi", "doctor", "satsang", "call", "prescription", "text", "size", "font", "akshar", "bhasha", "सत्संग", "कैब", "टैक्सी", "गाड़ी", "रिक्शा", "ऑटो", "कॉल", "फोन", "डॉक्टर", "पर्चा", "दवा", "बड़ा", "छोटा", "भाषा", "हिंदी", "अंग्रेज़", "अंग्रेज", "अक्षर"])

        if is_confirmation:
            feedback = (
                "Confirmed. Proceeding with your request now."
                if is_en
                else "Theek hai, anurodh ki pushti ho gayi hai aur karya shuru kiya ja raha hai."
            )
            return VoiceCommandResponse(
                recognized_text=transcript,
                spoken_feedback=feedback,
                intent="confirm_action",
                confidence=0.97,
                tool_call=AllowlistedToolCall(
                    tool_name="navigate_to_screen",
                    parameters={"action": "CONFIRM_PENDING"},
                    requires_confirmation=False
                )
            )

        # 6. Prescription / Medicine Reading & Lookup (Evaluated before general doctor appointment)
        if any(w in text for w in [
            "prescription", "parchi", "dawai", "medicine", "tablet", "dawakhana",
            "pill", "syrup", "jaankari", "dawa", "paracetamol", "capsule",
            "पर्चा", "पर्ची", "दवा", "दवाई", "गोली", "टैबलेट", "सिरप", "भेषज", "मेडिसिन", "जानकारी"
        ]):
            if any(w in text for w in ["parchi", "prescription", "scan", "photo", "padh", "camera", "स्कैन", "तस्वीर", "पढ़ो", "पढ़ कर", "कैमरा", "पर्चा", "पर्ची"]):
                feedback = (
                    "Opening the prescription scanner for you."
                    if is_en
                    else "Prescription scan karne ke liye camera khol rahe hain."
                )
                return VoiceCommandResponse(
                    recognized_text=transcript,
                    spoken_feedback=feedback,
                    intent="scan_prescription",
                    confidence=0.95,
                    tool_call=AllowlistedToolCall(
                        tool_name="scan_prescription",
                        parameters={"mode": "CAMERA_CAPTURE"},
                        requires_confirmation=False
                    )
                )
            else:
                feedback = (
                    "Opening medicine information search for you."
                    if is_en
                    else "Dawai jankaari khoj rahe hain."
                )
                return VoiceCommandResponse(
                    recognized_text=transcript,
                    spoken_feedback=feedback,
                    intent="search_medicine_information",
                    confidence=0.90,
                    tool_call=AllowlistedToolCall(
                        tool_name="search_medicine_information",
                        parameters={"query": transcript},
                        requires_confirmation=False
                    )
                )

        # 7. Ambulance (Immediate medical transport)
        if any(w in text for w in ["ambulance", "aspataal le jao", "hospital le jao", "एम्बुलेंस", "एम्बुलेन्स", "अस्पताल ले जाओ", "अस्पताल ले चलो", "अस्पताल ले"]):
            feedback = (
                "Opening ambulance assistance. Direct 112 emergency calling is available."
                if is_en
                else "Ambulance sahayata screen kholi ja rahi hai. 112 emergency dialing uplabdh hai."
            )
            return VoiceCommandResponse(
                recognized_text=transcript,
                spoken_feedback=feedback,
                intent="request_ride",
                confidence=0.98,
                tool_call=AllowlistedToolCall(
                    tool_name="request_ride",
                    parameters={"request_type": "AMBULANCE", "immediate_dialer": True},
                    requires_confirmation=False
                )
            )

        # 8. Cab / Taxi Booking (Requires two-step confirmation for elderly safety)
        if any(w in text for w in ["cab", "taxi", "gaadi", "auto", "ride", "rickshaw", "टैक्सी", "कैब", "गाड़ी", "ऑटो", "रिक्शा", "सवारी"]):
            dest = "nearby" if is_en else "Aas paas"
            if "mandir" in text or "temple" in text or "मंदिर" in text:
                dest = "Temple" if is_en else "Mandir"
            elif "hospital" in text or "doctor" in text or "clinic" in text or "अस्पताल" in text or "डॉक्टर" in text or "क्लिनिक" in text:
                dest = "Doctor Clinic"
            elif "market" in text or "bazaar" in text or "dukaan" in text or "बाज़ार" in text or "बाजार" in text or "दुकान" in text or "मंडी" in text:
                dest = "Market" if is_en else "Bazaar"

            feedback = (
                f"Starting a cab booking to {dest}. Please confirm."
                if is_en
                else f"{dest} ke liye cab booking shuru kar rahe hain. Kripya pushti karein."
            )
            prompt = (
                f"Would you like to book a cab to {dest}? Please confirm or cancel."
                if is_en
                else f"Kya aap {dest} ke liye cab book karna chahte hain? Haan ya Na bole."
            )
            return VoiceCommandResponse(
                recognized_text=transcript,
                spoken_feedback=feedback,
                intent="request_ride",
                confidence=0.95,
                tool_call=AllowlistedToolCall(
                    tool_name="request_ride",
                    parameters={"request_type": "CAB", "suggested_destination": dest},
                    requires_confirmation=True,
                    confirmation_prompt=prompt
                )
            )

        # 9. Calling / Video Calling (Family / Contacts)
        if any(w in text for w in ["call", "video call", "baat karni", "phone lagao", "bulao", "dial", "ring", "कॉल", "बात करनी", "फोन लगाओ", "बुलाओ", "डायल", "वीडियो कॉल", "मिलाओ"]):
            is_video = "video" in text or "वीडियो" in text
            target = "your contact" if is_en else "contact"
            if any(w in text for w in ["beta", "bete", "son", "बेटा", "बेटे"]):
                target = "Beta"
            elif any(w in text for w in ["beti", "daughter", "बेटी"]):
                target = "Beti"
            elif any(w in text for w in ["pota", "poti", "grandchild", "पोता", "पोती"]):
                target = "Pota"
            elif any(w in text for w in ["friend", "dost", "mitra", "दोस्त", "मित्र"]):
                target = "Dost"
            elif any(w in text for w in ["doctor", "dr", "डॉक्टर", "डा."]):
                target = "Doctor"

            feedback = (
                f"Opening contacts to start a {'video call' if is_video else 'voice call'} with {target}."
                if is_en
                else f"{target} ko {'video call' if is_video else 'voice call'} lagayi ja rahi hai."
            )
            return VoiceCommandResponse(
                recognized_text=transcript,
                spoken_feedback=feedback,
                intent="start_call",
                confidence=0.94,
                tool_call=AllowlistedToolCall(
                    tool_name="start_call",
                    parameters={"target_name": target, "is_video": is_video},
                    requires_confirmation=False
                )
            )

        # 10. Events / Satsang / Walk / Yoga
        if any(w in text for w in ["satsang", "kirtan", "event", "events", "gathering", "yoga", "walk", "tahalna", "program", "samaroh", "bajan", "community", "सत्संग", "कीर्तन", "आयोजन", "कार्यक्रम", "समारोह", "भजन", "सभा", "योग", "टहलना", "सैर", "घूमना", "समुदाय"]):
            category = "ALL"
            if "satsang" in text or "kirtan" in text or "bajan" in text or "सत्संग" in text or "कीर्तन" in text or "भजन" in text:
                category = "Satsang"
            elif "yoga" in text or "योग" in text:
                category = "Yoga"
            elif "walk" in text or "tahalna" in text or "टहलना" in text or "सैर" in text or "घूमना" in text:
                category = "Walking"
            elif "health" in text or "camp" in text or "स्वास्थ्य" in text or "शिविर" in text:
                category = "HealthCamp"

            if is_en:
                cat_label = f"{category} " if category != "ALL" else ""
                feedback = f"Showing nearby {cat_label}events for you."
            else:
                feedback = f"Aapke aas paas ke {category if category != 'ALL' else ''} karyakram dikhaye ja rahe hain."

            return VoiceCommandResponse(
                recognized_text=transcript,
                spoken_feedback=feedback,
                intent="search_events",
                confidence=0.96,
                tool_call=AllowlistedToolCall(
                    tool_name="search_events",
                    parameters={"category": category},
                    requires_confirmation=False
                )
            )

        # 11. Doctor Appointment
        if any(w in text for w in ["doctor", "appointment", "clinic", "ilaaj", "checkup", "vaidya", "consultation", "डॉक्टर", "अपॉइंटमेंट", "क्लिनिक", "इलाज", "चेकअप", "परामर्श", "चिकित्सक", "जांच"]):
            feedback = (
                "Opening doctor appointments for you."
                if is_en
                else "Doctor appointment booking screen khol di gayi hai."
            )
            return VoiceCommandResponse(
                recognized_text=transcript,
                spoken_feedback=feedback,
                intent="schedule_appointment",
                confidence=0.93,
                tool_call=AllowlistedToolCall(
                    tool_name="schedule_appointment",
                    parameters={"action": "OPEN_SCHEDULER"},
                    requires_confirmation=False
                )
            )

        # 12. Accessibility Settings: Text Size
        if any(w in text for w in ["text size", "akshar", "bada kar do", "chhota kar do", "font", "larger font", "smaller font", "टेक्स्ट", "फॉन्ट", "अक्षर", "आकार", "बड़ा", "छोटा", "मोटा", "शब्द"]):
            is_larger = any(w in text for w in ["bada", "large", "increase", "mota", "bigger", "बड़ा", "बड़े", "मोटा", "बढ़ाओ", "बढ़ा"])
            new_scale = 1.4 if is_larger else 1.0
            feedback = (
                f"Opening settings to make text {'larger' if is_larger else 'normal size'}."
                if is_en
                else f"Font size {'bada' if is_larger else 'samanya'} kar diya gaya hai."
            )
            return VoiceCommandResponse(
                recognized_text=transcript,
                spoken_feedback=feedback,
                intent="change_accessibility_settings",
                confidence=0.95,
                tool_call=AllowlistedToolCall(
                    tool_name="change_accessibility_settings",
                    parameters={"font_scale": new_scale},
                    requires_confirmation=False
                )
            )

        # 13. Accessibility Settings: Language Selection (Hindi and English only)
        if any(w in text for w in ["hindi", "english", "bhasha", "language", "हिंदी", "अंग्रेज़ी", "अंग्रेजी", "भाषा"]):
            lang = "hi"
            lang_name = "Hindi"
            if "english" in text or "अंग्रेज़" in text or "अंग्रेज" in text:
                lang = "en"
                lang_name = "English"

            feedback = (
                f"Opening settings to switch language to {lang_name}."
                if is_en
                else f"Bhasha {lang_name} mein badal di gayi hai."
            )
            return VoiceCommandResponse(
                recognized_text=transcript,
                spoken_feedback=feedback,
                intent="change_accessibility_settings",
                confidence=0.97,
                tool_call=AllowlistedToolCall(
                    tool_name="change_accessibility_settings",
                    parameters={"preferred_language": lang},
                    requires_confirmation=False
                )
            )

        # 14. Accessibility Settings: Theme (Dark / Light)
        if any(w in text for w in ["dark mode", "light mode", "theme", "raat", "din", "डार्क", "लाइट", "थीम", "रात", "दिन"]):
            mode = "dark" if any(w in text for w in ["dark", "raat", "डार्क", "रात"]) else "light"
            feedback = (
                f"Opening settings to switch to {'Dark' if mode == 'dark' else 'Light'} mode."
                if is_en
                else f"{'Dark' if mode == 'dark' else 'Light'} mode chalu kar diya gaya hai."
            )
            return VoiceCommandResponse(
                recognized_text=transcript,
                spoken_feedback=feedback,
                intent="change_accessibility_settings",
                confidence=0.96,
                tool_call=AllowlistedToolCall(
                    tool_name="change_accessibility_settings",
                    parameters={"theme_mode": mode},
                    requires_confirmation=False
                )
            )

        # 15. Fallback / Clarification needed
        feedback = (
            "I didn't quite catch that. Would you like to see events, book a cab, or call family?"
            if is_en
            else "Mujhe samajh nahi aaya. Kya aap Satsang dekhna chahte hain, Cab book karna chahte hain, ya Call karna chahte hain?"
        )
        return VoiceCommandResponse(
            recognized_text=transcript,
            spoken_feedback=feedback,
            intent="unknown",
            confidence=0.35,
            needs_clarification=True,
            clarification_options=[
                "Show nearby events" if is_en else "Satsang aur events dekhein",
                "Book a cab" if is_en else "Cab book karein",
                "Call family" if is_en else "Bete ko call karein",
                "Emergency SOS"
            ]
        )

voice_assistant_service = VoiceAssistantService()
