#!/usr/bin/env python3
"""Stand-in for the Gemini REST API, for emulator tests only (see e2e.sh).

Answers generateContent with canned replies chosen from the prompt, and logs each
request (path, whether an API key header came, prompt start, whether car data was sent)
to the file given as the first argument. Replies are invented, not real AI output.
"""
import base64
import json
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

LOG = sys.argv[1] if len(sys.argv) > 1 else "mock_gemini.log"
PORT = int(sys.argv[2]) if len(sys.argv) > 2 else 8089

CODES = {"items": [
    {"code": "P0301", "meaning": "MOCK: Misfire detected in cylinder 1",
     "likely_causes": ["Worn spark plug", "Ignition coil"], "urgency": "soon",
     "what_to_do": "Get the plugs and coil on cylinder 1 checked within a week.",
     "dealer_cost_inr": "₹1,500–₹4,000", "local_garage_cost_inr": "₹800–₹2,500", "confidence": "medium"},
    {"code": "P0420", "meaning": "MOCK: Catalyst efficiency below threshold",
     "likely_causes": ["Ageing catalytic converter"], "urgency": "drive",
     "what_to_do": "Recheck after fixing the misfire.", "dealer_cost_inr": "₹0–₹45,000",
     "local_garage_cost_inr": "₹0–₹30,000", "confidence": "low"},
    {"code": "P0171", "meaning": "MOCK: System too lean (bank 1)",
     "likely_causes": ["Vacuum leak"], "urgency": "soon", "what_to_do": "Check intake hoses.",
     "dealer_cost_inr": "₹500–₹3,000", "local_garage_cost_inr": "₹300–₹2,000", "confidence": "medium"},
]}


LIGHTS = {"lights": [{"name": "MOCK: Check-engine light", "color": "amber", "meaning": "The engine computer has logged a fault.",
                       "urgency": "soon", "action": "Scan the codes on the Health tab."}],
          "note": "MOCK note: the photo is a test image."}
DOC = {"type": "fuel_bill", "date": None, "expiry_date": None, "amount_inr": 3200, "litres": 31.5,
       "price_per_litre": 101.6, "odometer_km": 8600, "provider": "MOCK Pump", "summary": "MOCK fuel receipt from MOCK Pump"}
AUDIT = {"workshop": "MOCK Motors", "date": None, "odometer_on_bill": None,
         "items": [{"item": "Engine oil and filter", "amount_inr": 2400, "verdict": "needed", "reason": "Due every 10,000 km / 1 year."},
                   {"item": "Engine flush", "amount_inr": 900, "verdict": "upsell", "reason": "MOCK upsell: not in the schedule."}],
         "total_inr": 3300, "possible_savings_inr": 900, "summary": "MOCK audit: question the engine flush.",
         "questions_to_ask": ["Why is an engine flush needed?"]}
NOISE = {"heard": "MOCK noise: a faint rattle", "likely_causes": [{"cause": "Loose heat shield", "likelihood": "medium",
         "how_to_check": "Tap the exhaust heat shield when cold."}], "urgency": "monitor",
         "advice": "Get it checked at the next service.", "confidence_note": "Phone recordings are noisy."}


def kind_of(prompt):
    for k, key in (("codes", "Fault codes read from the car"), ("coach", "Coach the owner"), ("lights", "instrument cluster"),
                   ("doc", "Read this car-related document"), ("audit", "service invoice / estimate"), ("noise", "recording of a noise")):
        if key in prompt:
            return k
    return "chat"


def reply_text(prompt):
    if "Fault codes read from the car" in prompt:
        return json.dumps(CODES)
    if "Coach the owner" in prompt:
        return "MOCK COACH: Smooth trip. Ease off earlier before stops to gain about 0.5 km/l."
    if "instrument cluster" in prompt:
        return json.dumps(LIGHTS)
    if "Read this car-related document" in prompt:
        return json.dumps(DOC)
    if "service invoice / estimate" in prompt:
        return json.dumps(AUDIT)
    if "recording of a noise" in prompt:
        return json.dumps(NOISE)
    return "MOCK REPLY: Your Seltos looks **healthy** in the data I was sent.\n- Battery normal\n- No stored codes"


def jpeg_size(b):
    """(width, height) of a JPEG or PNG, read from its header; None if neither."""
    if b[:8] == b"\x89PNG\r\n\x1a\n":
        return int.from_bytes(b[16:20], "big"), int.from_bytes(b[20:24], "big")
    if b[:2] != b"\xff\xd8":
        return None
    i = 2
    while i + 9 < len(b):
        if b[i] != 0xFF:
            i += 1; continue
        m = b[i + 1]
        if m in (0xC0, 0xC1, 0xC2):
            return int.from_bytes(b[i + 7:i + 9], "big"), int.from_bytes(b[i + 5:i + 7], "big")
        i += 2 + int.from_bytes(b[i + 2:i + 4], "big")
    return None


def media_of(req):
    out = []
    for c in req.get("contents", []):
        for p in c.get("parts", []):
            d = p.get("inline_data") or p.get("inlineData")
            if d:
                raw = base64.b64decode(d.get("data", ""))
                out.append({"mime": d.get("mime_type") or d.get("mimeType"), "bytes": len(raw), "size": jpeg_size(raw)})
    return out


class H(BaseHTTPRequestHandler):
    def do_POST(self):
        body = self.rfile.read(int(self.headers.get("Content-Length", 0) or 0))
        try:
            req = json.loads(body or b"{}")
        except ValueError:
            req = {}
        texts = [p.get("text", "") for c in req.get("contents", []) for p in c.get("parts", [])]
        prompt = "\n".join(texts)
        with open(LOG, "a") as f:
            f.write(json.dumps({
                "path": self.path,
                "has_key": bool(self.headers.get("x-goog-api-key")),
                "has_car_data": "CAR DATA" in prompt,
                "json_mode": req.get("generationConfig", {}).get("responseMimeType") == "application/json",
                "prompt_start": prompt[:160],
                "kind": kind_of(prompt),
                "media": media_of(req),
                "car_data": prompt[prompt.find("CAR DATA"):][:1500] if "CAR DATA" in prompt else "",
            }) + "\n")
        if ":generateContent" not in self.path:
            self.send_response(404); self.end_headers(); return
        out = json.dumps({"candidates": [{"content": {"role": "model", "parts": [{"text": reply_text(prompt)}]}}]}).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(out)))
        self.end_headers()
        self.wfile.write(out)

    def log_message(self, *a):
        pass


ThreadingHTTPServer(("127.0.0.1", PORT), H).serve_forever()
