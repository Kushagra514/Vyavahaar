import re
from dataclasses import dataclass
from typing import Any, Callable, Dict, List, Optional, Tuple

from app.schemas.assistant import AllowlistedToolCall, VoiceCommandResponse


@dataclass
class IntentCandidate:
    """Scored NLU intent candidate before ambiguity and threshold checks."""

    intent: str
    confidence: float
    label: str
    build_response: Callable[[], VoiceCommandResponse]


class VoiceAssistantService:
    """
    Multilingual NLU intent parser and allowlisted tool router
    tailored for Indian senior citizens speaking Hindi, English, or Hinglish.
    Note: Strictly supports Hindi and English; other languages are politely declined.
    """

    MIN_CONFIDENCE_THRESHOLD = 0.65
    AMBIGUITY_MARGIN = 0.15
    FALLBACK_GUIDANCE = (
        "Main samajh nahi paaya. Aap satsang dekhne, cab book karne, "
        "ya dawai khojne ke liye keh sakte hain."
    )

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
        "send_sos_alert",
    ]

    SOS_TERMS = [
        "sos", "emergency", "bachao", "madad", "help", "112", "khatra",
        "sahayata", "danger", "police",
        "बचाओ", "मदद", "खतरा", "ख़तरा", "संकट", "आपात", "सहायता", "पुलिस", "डर", "बैचाओ",
    ]

    UNSUPPORTED_LANGUAGES = [
        "kannada", "bengali", "marathi", "tamil", "telugu", "gujarati",
        "कन्नड़", "बंगाली", "मराठी", "तमिल", "तेलुगु", "गुजराती",
    ]

    NEGATION_PHRASES = [
        "mat karo", "mat karna", "mat dikhao", "mat book", "mat lagao", "mat bhejo",
        "rok do", "band karo", "don t", "dont", "do not",
        "ruk jao", "rehne do",
        "मत करो", "मत करना", "मत दिखाओ", "मत बुक", "रोक दो", "बंद करो",
        "रुक जाओ", "छोड़ दो",
    ]

    NEGATION_TOKENS = [
        "mat", "nahi", "na", "no", "not", "never", "cancel", "abort", "stop", "wapas",
        "मत", "नहीं", "ना", "नही", "रद्द", "वापस", "रोको",
    ]

    CONFIRMATION_TOKENS = ["haan", "ha", "yes", "confirm", "हाँ", "हां", "पुष्टि"]
    CONFIRMATION_PHRASES = [
        "theek hai", "sahi hai", "kar do", "aage badho", "ok", "sure", "proceed",
        "ठीक है", "सही है", "शुरू करो", "बढ़ाओ",
    ]

    CAB_TERMS = [
        "cab", "taxi", "gaadi", "auto", "ride", "rickshaw",
        "टैक्सी", "कैब", "गाड़ी", "ऑटो", "रिक्शा", "सवारी",
    ]
    EVENT_TERMS = [
        "satsang", "kirtan", "event", "events", "gathering", "yoga", "walk",
        "tahalna", "program", "samaroh", "bajan", "bhajan", "community", "karyakram",
        "सत्संग", "कीर्तन", "आयोजन", "कार्यक्रम", "समारोह", "भजन", "सभा",
        "योग", "टहलना", "सैर", "घूमना", "समुदाय",
    ]
    MEDICINE_TERMS = [
        "prescription", "parchi", "dawai", "medicine", "tablet", "dawakhana",
        "pill", "syrup", "dawa", "paracetamol", "capsule",
        "पर्चा", "पर्ची", "दवा", "दवाई", "गोली", "टैबलेट", "सिरप", "भेषज", "मेडिसिन",
    ]
    SCAN_TERMS = [
        "parchi", "prescription", "scan", "photo", "padh", "camera",
        "स्कैन", "तस्वीर", "पढ़ो", "पढ़ कर", "कैमरा", "पर्चा", "पर्ची",
    ]
    CALL_TERMS = [
        "call", "video call", "baat karni", "phone lagao", "bulao", "dial", "ring",
        "कॉल", "बात करनी", "फोन लगाओ", "बुलाओ", "डायल", "वीडियो कॉल", "मिलाओ",
    ]
    APPOINTMENT_TERMS = [
        "appointment", "clinic", "ilaaj", "checkup", "vaidya", "consultation",
        "अपॉइंटमेंट", "क्लिनिक", "इलाज", "चेकअप", "परामर्श", "चिकित्सक", "जांच",
    ]
    DOCTOR_TERMS = ["doctor", "dr", "डॉक्टर", "डा"]
    ACTION_VERBS = [
        "book", "karo", "karna", "dikhao", "show", "lagao", "kholo", "open",
        "search", "khojo", "find", "scan", "schedule", "chahiye", "batao",
        "करो", "करना", "दिखाओ", "लगाओ", "खोलो", "खोजो",
    ]

    @staticmethod
    def _normalize(transcript: str) -> Tuple[str, List[str]]:
        raw_text = transcript.strip().lower()
        # Keep word characters, whitespace, and Devanagari block (including matras).
        cleaned = re.sub(r"[^\w\s\u0900-\u097F]", " ", raw_text)
        text = re.sub(r"\s+", " ", cleaned).strip()
        return text, text.split()

    @staticmethod
    def _contains_term(text: str, tokens: List[str], term: str) -> bool:
        if " " in term:
            return bool(re.search(rf"(?<!\S){re.escape(term)}(?!\S)", text))
        return term in tokens

    def _matched_terms(self, text: str, tokens: List[str], terms: List[str]) -> List[str]:
        return [term for term in terms if self._contains_term(text, tokens, term)]

    def _handle_negation(
        self, transcript: str, text: str, tokens: List[str]
    ) -> Optional[VoiceCommandResponse]:
        has_negation_phrase = any(
            self._contains_term(text, tokens, phrase) for phrase in self.NEGATION_PHRASES
        )
        has_negation_token = any(tok in self.NEGATION_TOKENS for tok in tokens)

        if not (has_negation_phrase or has_negation_token):
            return None

        if self._matched_terms(text, tokens, self.CAB_TERMS):
            feedback = "Theek hai, cab booking radd kar di gayi hai."
        elif self._matched_terms(text, tokens, self.EVENT_TERMS):
            feedback = "Theek hai, karyakram radd kar diya gaya hai."
        elif self._matched_terms(text, tokens, self.MEDICINE_TERMS):
            feedback = "Theek hai, dawai jankaari radd kar di gayi hai."
        elif self._matched_terms(text, tokens, self.APPOINTMENT_TERMS + self.DOCTOR_TERMS):
            feedback = "Theek hai, doctor appointment anurodh radd kar diya gaya hai."
        elif self._matched_terms(text, tokens, self.CALL_TERMS):
            feedback = "Theek hai, call anurodh radd kar diya gaya hai."
        elif len(tokens) <= 3:
            feedback = "Theek hai, anurodh radd kar diya gaya hai."
        else:
            feedback = (
                "Theek hai, karya radd kar diya gaya hai. "
                "Main aapki kya madad kar sakta hoon?"
            )

        return VoiceCommandResponse(
            recognized_text=transcript,
            spoken_feedback=feedback,
            intent="cancelled",
            confidence=0.98,
            tool_call=AllowlistedToolCall(
                tool_name="navigate_to_screen",
                parameters={"screen": "HOME"},
                requires_confirmation=False,
            ),
        )

    def _is_pure_confirmation(self, text: str, tokens: List[str]) -> bool:
        has_confirm = any(tok in self.CONFIRMATION_TOKENS for tok in tokens) or any(
            self._contains_term(text, tokens, phrase) for phrase in self.CONFIRMATION_PHRASES
        )
        if not has_confirm:
            return False

        # Never treat a phrase containing a specific domain keyword as a bare confirmation.
        domain_terms = (
            self.CAB_TERMS
            + self.EVENT_TERMS
            + self.MEDICINE_TERMS
            + self.CALL_TERMS
            + self.APPOINTMENT_TERMS
            + self.DOCTOR_TERMS
            + [
                "text", "size", "font", "akshar", "bhasha", "language", "theme",
                "hindi", "english", "dark", "light",
                "अक्षर", "भाषा", "हिंदी", "अंग्रेज़ी", "अंग्रेजी", "बड़ा", "छोटा",
            ]
        )
        return not bool(self._matched_terms(text, tokens, domain_terms))

    def _score_intents(
        self, transcript: str, text: str, tokens: List[str]
    ) -> List[IntentCandidate]:
        candidates: List[IntentCandidate] = []
        has_action = bool(self._matched_terms(text, tokens, self.ACTION_VERBS))

        # 1. Prescription scan vs Medicine lookup
        med_matches = self._matched_terms(text, tokens, self.MEDICINE_TERMS)
        scan_matches = self._matched_terms(text, tokens, self.SCAN_TERMS)
        if med_matches or scan_matches:
            if scan_matches and any(
                self._contains_term(text, tokens, t)
                for t in ["parchi", "prescription", "scan", "photo", "camera", "स्कैन", "तस्वीर", "कैमरा", "पर्चा", "पर्ची"]
            ):
                score = min(0.97, 0.80 + 0.06 * len(set(med_matches + scan_matches)))
                candidates.append(
                    IntentCandidate(
                        intent="scan_prescription",
                        confidence=round(score, 2),
                        label="Prescription scan karein",
                        build_response=lambda s=score: VoiceCommandResponse(
                            recognized_text=transcript,
                            spoken_feedback="Prescription scan karne ke liye camera khol rahe hain.",
                            intent="scan_prescription",
                            confidence=round(s, 2),
                            tool_call=AllowlistedToolCall(
                                tool_name="scan_prescription",
                                parameters={"mode": "CAMERA_CAPTURE"},
                                requires_confirmation=False,
                            ),
                        ),
                    )
                )
            elif med_matches:
                info_cue = self._contains_term(text, tokens, "jaankari") or self._contains_term(text, tokens, "jankaari") or self._contains_term(text, tokens, "जानकारी")
                score = min(0.95, 0.78 + 0.06 * len(set(med_matches)) + (0.06 if (has_action or info_cue) else 0.0))
                candidates.append(
                    IntentCandidate(
                        intent="search_medicine_information",
                        confidence=round(score, 2),
                        label="Dawai ki jankaari khojein",
                        build_response=lambda s=score: VoiceCommandResponse(
                            recognized_text=transcript,
                            spoken_feedback="Dawai jankaari khoj rahe hain.",
                            intent="search_medicine_information",
                            confidence=round(s, 2),
                            tool_call=AllowlistedToolCall(
                                tool_name="search_medicine_information",
                                parameters={"query": transcript},
                                requires_confirmation=False,
                            ),
                        ),
                    )
                )

        # 2. Ambulance (immediate medical transport)
        ambulance_terms = [
            "ambulance", "aspataal le jao", "hospital le jao",
            "एम्बुलेंस", "एम्बुलेन्स", "अस्पताल ले जाओ", "अस्पताल ले चलो", "अस्पताल ले",
        ]
        if self._matched_terms(text, tokens, ambulance_terms):
            candidates.append(
                IntentCandidate(
                    intent="request_ride_ambulance",
                    confidence=0.98,
                    label="Ambulance bulayein",
                    build_response=lambda: VoiceCommandResponse(
                        recognized_text=transcript,
                        spoken_feedback="Ambulance sahayata screen kholi ja rahi hai. 112 emergency dialing uplabdh hai.",
                        intent="request_ride",
                        confidence=0.98,
                        tool_call=AllowlistedToolCall(
                            tool_name="request_ride",
                            parameters={"request_type": "AMBULANCE", "immediate_dialer": True},
                            requires_confirmation=False,
                        ),
                    ),
                )
            )

        # 3. Cab / Taxi Booking (two-step confirmation for elderly safety)
        cab_matches = self._matched_terms(text, tokens, self.CAB_TERMS)
        if cab_matches:
            dest = "Aas paas"
            has_dest = False
            if self._matched_terms(text, tokens, ["mandir", "temple", "मंदिर"]):
                dest = "Mandir"
                has_dest = True
            elif self._matched_terms(text, tokens, ["hospital", "doctor", "clinic", "अस्पताल", "डॉक्टर", "क्लिनिक"]):
                dest = "Doctor Clinic"
                has_dest = True
            elif self._matched_terms(text, tokens, ["market", "bazaar", "dukaan", "बाज़ार", "बाजार", "दुकान", "मंडी"]):
                dest = "Bazaar"
                has_dest = True

            score = min(0.96, 0.78 + (0.08 if has_action else 0.0) + (0.09 if has_dest else 0.0))
            candidates.append(
                IntentCandidate(
                    intent="request_ride",
                    confidence=round(score, 2),
                    label=f"{dest} ke liye cab book karein",
                    build_response=lambda s=score, d=dest: VoiceCommandResponse(
                        recognized_text=transcript,
                        spoken_feedback=f"{d} ke liye cab booking shuru kar rahe hain. Kripya pushti karein.",
                        intent="request_ride",
                        confidence=round(s, 2),
                        tool_call=AllowlistedToolCall(
                            tool_name="request_ride",
                            parameters={"request_type": "CAB", "suggested_destination": d},
                            requires_confirmation=True,
                            confirmation_prompt=f"Kya aap {d} ke liye cab book karna chahte hain? Haan ya Na bole.",
                        ),
                    ),
                )
            )

        # 4. Calling / Video Calling
        call_matches = self._matched_terms(text, tokens, self.CALL_TERMS)
        if call_matches:
            is_video = bool(self._matched_terms(text, tokens, ["video", "वीडियो"]))
            target = "contact"
            has_target = False
            if self._matched_terms(text, tokens, ["beta", "bete", "son", "बेटा", "बेटे"]):
                target = "Beta"
                has_target = True
            elif self._matched_terms(text, tokens, ["beti", "daughter", "बेटी"]):
                target = "Beti"
                has_target = True
            elif self._matched_terms(text, tokens, ["pota", "poti", "grandchild", "पोता", "पोती"]):
                target = "Pota"
                has_target = True
            elif self._matched_terms(text, tokens, ["friend", "dost", "mitra", "दोस्त", "मित्र"]):
                target = "Dost"
                has_target = True
            elif self._matched_terms(text, tokens, self.DOCTOR_TERMS):
                target = "Doctor"
                has_target = True

            score = min(0.96, 0.78 + (0.08 if has_target else 0.0) + (0.08 if is_video else 0.0))
            candidates.append(
                IntentCandidate(
                    intent="start_call",
                    confidence=round(score, 2),
                    label=f"{target} ko {'video call' if is_video else 'call'} karein",
                    build_response=lambda s=score, t=target, v=is_video: VoiceCommandResponse(
                        recognized_text=transcript,
                        spoken_feedback=f"{t} ko {'video call' if v else 'voice call'} lagayi ja rahi hai.",
                        intent="start_call",
                        confidence=round(s, 2),
                        tool_call=AllowlistedToolCall(
                            tool_name="start_call",
                            parameters={"target_name": t, "is_video": v},
                            requires_confirmation=False,
                        ),
                    ),
                )
            )

        # 5. Events / Satsang / Yoga / Walk
        event_matches = self._matched_terms(text, tokens, self.EVENT_TERMS)
        if event_matches:
            category = "ALL"
            if self._matched_terms(text, tokens, ["satsang", "kirtan", "bajan", "bhajan", "सत्संग", "कीर्तन", "भजन"]):
                category = "Satsang"
            elif self._matched_terms(text, tokens, ["yoga", "योग"]):
                category = "Yoga"
            elif self._matched_terms(text, tokens, ["walk", "tahalna", "टहलना", "सैर", "घूमना"]):
                category = "Walking"
            elif self._matched_terms(text, tokens, ["health", "camp", "स्वास्थ्य", "शिविर"]):
                category = "HealthCamp"

            score = min(0.96, 0.78 + 0.06 * len(set(event_matches)) + (0.06 if has_action else 0.0))
            candidates.append(
                IntentCandidate(
                    intent="search_events",
                    confidence=round(score, 2),
                    label="Satsang aur events dekhein",
                    build_response=lambda s=score, c=category: VoiceCommandResponse(
                        recognized_text=transcript,
                        spoken_feedback=f"Aapke aas paas ke {c if c != 'ALL' else ''} karyakram dikhaye ja rahe hain.",
                        intent="search_events",
                        confidence=round(s, 2),
                        tool_call=AllowlistedToolCall(
                            tool_name="search_events",
                            parameters={"category": c},
                            requires_confirmation=False,
                        ),
                    ),
                )
            )

        # 6. Doctor Appointment (distinguish explicit appointment vs bare "doctor")
        appt_matches = self._matched_terms(text, tokens, self.APPOINTMENT_TERMS)
        doctor_matches = self._matched_terms(text, tokens, self.DOCTOR_TERMS)
        if appt_matches:
            score = min(0.95, 0.80 + 0.05 * len(set(appt_matches + doctor_matches)) + (0.05 if has_action else 0.0))
            candidates.append(
                IntentCandidate(
                    intent="schedule_appointment",
                    confidence=round(score, 2),
                    label="Doctor appointment book karein",
                    build_response=lambda s=score: VoiceCommandResponse(
                        recognized_text=transcript,
                        spoken_feedback="Doctor appointment booking screen khol di gayi hai.",
                        intent="schedule_appointment",
                        confidence=round(s, 2),
                        tool_call=AllowlistedToolCall(
                            tool_name="schedule_appointment",
                            parameters={"action": "OPEN_SCHEDULER"},
                            requires_confirmation=False,
                        ),
                    ),
                )
            )
        elif doctor_matches and not call_matches and not cab_matches and not (med_matches or scan_matches):
            # Bare "doctor" without call/cab/appointment verb is ambiguous for senior safety.
            candidates.append(
                IntentCandidate(
                    intent="schedule_appointment",
                    confidence=0.52,
                    label="Doctor appointment book karein",
                    build_response=lambda: VoiceCommandResponse(
                        recognized_text=transcript,
                        spoken_feedback="Doctor appointment booking screen khol di gayi hai.",
                        intent="schedule_appointment",
                        confidence=0.52,
                        tool_call=AllowlistedToolCall(
                            tool_name="schedule_appointment",
                            parameters={"action": "OPEN_SCHEDULER"},
                            requires_confirmation=False,
                        ),
                    ),
                )
            )
            candidates.append(
                IntentCandidate(
                    intent="start_call",
                    confidence=0.50,
                    label="Doctor ko call karein",
                    build_response=lambda: VoiceCommandResponse(
                        recognized_text=transcript,
                        spoken_feedback="Doctor ko voice call lagayi ja rahi hai.",
                        intent="start_call",
                        confidence=0.50,
                        tool_call=AllowlistedToolCall(
                            tool_name="start_call",
                            parameters={"target_name": "Doctor", "is_video": False},
                            requires_confirmation=False,
                        ),
                    ),
                )
            )

        # 7. Accessibility Settings: Text Size
        text_size_terms = [
            "text size", "akshar", "bada kar do", "chhota kar do", "font",
            "larger font", "smaller font", "टेक्स्ट", "फॉन्ट", "अक्षर",
            "आकार", "बड़ा", "छोटा", "मोटा", "शब्द",
        ]
        size_matches = self._matched_terms(text, tokens, text_size_terms)
        if size_matches:
            is_larger = bool(
                self._matched_terms(
                    text, tokens, ["bada", "large", "increase", "mota", "bigger", "बड़ा", "बड़े", "मोटा", "बढ़ाओ", "बढ़ा"]
                )
            )
            new_scale = 1.4 if is_larger else 1.0
            score = min(0.96, 0.85 + 0.05 * len(set(size_matches)))
            candidates.append(
                IntentCandidate(
                    intent="change_accessibility_settings",
                    confidence=round(score, 2),
                    label="Text size badlein",
                    build_response=lambda s=score, lg=is_larger, sc=new_scale: VoiceCommandResponse(
                        recognized_text=transcript,
                        spoken_feedback=f"Font size {'bada' if lg else 'samanya'} kar diya gaya hai.",
                        intent="change_accessibility_settings",
                        confidence=round(s, 2),
                        tool_call=AllowlistedToolCall(
                            tool_name="change_accessibility_settings",
                            parameters={"font_scale": sc},
                            requires_confirmation=False,
                        ),
                    ),
                )
            )

        # 8. Accessibility Settings: Language Selection
        lang_terms = ["hindi", "english", "bhasha", "language", "हिंदी", "अंग्रेज़ी", "अंग्रेजी", "अंग्रेज़", "भाषा"]
        lang_matches = self._matched_terms(text, tokens, lang_terms)
        if lang_matches:
            is_en = bool(self._matched_terms(text, tokens, ["english", "अंग्रेज़ी", "अंग्रेजी", "अंग्रेज़"]))
            lang = "en" if is_en else "hi"
            lang_name = "English" if is_en else "Hindi"
            score = min(0.97, 0.87 + 0.05 * len(set(lang_matches)))
            candidates.append(
                IntentCandidate(
                    intent="change_accessibility_settings",
                    confidence=round(score, 2),
                    label=f"Bhasha {lang_name} karein",
                    build_response=lambda s=score, l=lang, ln=lang_name: VoiceCommandResponse(
                        recognized_text=transcript,
                        spoken_feedback=f"Bhasha {ln} mein badal di gayi hai.",
                        intent="change_accessibility_settings",
                        confidence=round(s, 2),
                        tool_call=AllowlistedToolCall(
                            tool_name="change_accessibility_settings",
                            parameters={"preferred_language": l},
                            requires_confirmation=False,
                        ),
                    ),
                )
            )

        # 9. Accessibility Settings: Theme (Dark / Light)
        theme_terms = ["dark mode", "light mode", "theme", "raat", "din", "डार्क", "लाइट", "थीम", "रात", "दिन"]
        theme_matches = self._matched_terms(text, tokens, theme_terms)
        if theme_matches:
            mode = "dark" if self._matched_terms(text, tokens, ["dark", "raat", "डार्क", "रात"]) else "light"
            score = min(0.96, 0.86 + 0.05 * len(set(theme_matches)))
            candidates.append(
                IntentCandidate(
                    intent="change_accessibility_settings",
                    confidence=round(score, 2),
                    label=f"{'Dark' if mode == 'dark' else 'Light'} mode lagayein",
                    build_response=lambda s=score, m=mode: VoiceCommandResponse(
                        recognized_text=transcript,
                        spoken_feedback=f"{'Dark' if m == 'dark' else 'Light'} mode chalu kar diya gaya hai.",
                        intent="change_accessibility_settings",
                        confidence=round(s, 2),
                        tool_call=AllowlistedToolCall(
                            tool_name="change_accessibility_settings",
                            parameters={"theme_mode": m},
                            requires_confirmation=False,
                        ),
                    ),
                )
            )

        return sorted(candidates, key=lambda c: c.confidence, reverse=True)

    def _build_clarification_response(
        self, transcript: str, candidates: List[IntentCandidate]
    ) -> VoiceCommandResponse:
        options = [c.label for c in candidates[:3]]
        return VoiceCommandResponse(
            recognized_text=transcript,
            spoken_feedback=(
                f"Kripya spasht karein, aap kya karna chahte hain: "
                f"{' ya '.join(options[:2])}?"
            ),
            intent="clarification_needed",
            confidence=round(min(0.60, candidates[0].confidence * 0.75), 2),
            tool_call=None,
            needs_clarification=True,
            clarification_options=options,
        )

    def _build_fallback_response(
        self, transcript: str, best_score: float = 0.25
    ) -> VoiceCommandResponse:
        return VoiceCommandResponse(
            recognized_text=transcript,
            spoken_feedback=self.FALLBACK_GUIDANCE,
            intent="unknown",
            confidence=round(min(best_score, 0.45), 2),
            tool_call=None,
            needs_clarification=True,
            clarification_options=[
                "Satsang aur events dekhein",
                "Cab book karein",
                "Dawai khojein",
                "Emergency SOS",
            ],
        )

    def process_command(self, transcript: str, detected_language: str = "hi") -> VoiceCommandResponse:
        text, tokens = self._normalize(transcript)
        if not text:
            return self._build_fallback_response(transcript, best_score=0.0)

        # 1. Emergency / SOS / 112 (Highest priority, immediate dispatch)
        if self._matched_terms(text, tokens, self.SOS_TERMS):
            return VoiceCommandResponse(
                recognized_text=transcript,
                spoken_feedback="Aapka SOS alert khola ja raha hai. Direct 112 call aur parivar ko sandesh taiyaar hai.",
                intent="send_sos_alert",
                confidence=0.99,
                tool_call=AllowlistedToolCall(
                    tool_name="send_sos_alert",
                    parameters={"emergency_type": "GENERAL_SOS", "trigger_112": True},
                    requires_confirmation=False,
                ),
            )

        # 2. Unsupported Language Detection
        if self._matched_terms(text, tokens, self.UNSUPPORTED_LANGUAGES):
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
        negation_response = self._handle_negation(transcript, text, tokens)
        if negation_response is not None:
            return negation_response

        # 4. Bare Confirmation Responses (e.g. "haan", "yes", "confirm", "theek hai")
        if self._is_pure_confirmation(text, tokens):
            return VoiceCommandResponse(
                recognized_text=transcript,
                spoken_feedback="Theek hai, anurodh ki pushti ho gayi hai aur karya shuru kiya ja raha hai.",
                intent="confirm_action",
                confidence=0.97,
                tool_call=AllowlistedToolCall(
                    tool_name="navigate_to_screen",
                    parameters={"action": "CONFIRM_PENDING"},
                    requires_confirmation=False,
                ),
            )

        # 5. Scored Intent Routing, Ambiguity Clarification, and Fallback
        candidates = self._score_intents(transcript, text, tokens)
        if not candidates:
            return self._build_fallback_response(transcript, best_score=0.25)

        top = candidates[0]
        if len(candidates) >= 2 and (top.confidence - candidates[1].confidence) < self.AMBIGUITY_MARGIN:
            return self._build_clarification_response(transcript, candidates)

        if top.confidence < self.MIN_CONFIDENCE_THRESHOLD:
            return self._build_fallback_response(transcript, best_score=top.confidence)

        return top.build_response()


voice_assistant_service = VoiceAssistantService()
