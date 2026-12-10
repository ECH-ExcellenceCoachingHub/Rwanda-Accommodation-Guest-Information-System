#!/usr/bin/env python3
"""Obtain an access token for a SYNTHETIC development user from the local Keycloak.

Performs the real browser flow (authorization code + PKCE, password + TOTP) because the realm
deliberately disables the password grant. Reads credentials from deploy/compose/.env and prints
only the access token, so it can be piped:  TOKEN=$(python scripts/dev/get-dev-token.py hotel.manager)

Development only. Never point this at a non-development identity provider.
"""
import base64
import hashlib
import hmac
import html
import http.cookiejar
import json
import re
import secrets
import struct
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

KEYCLOAK = "http://localhost:8081/realms/ragis/protocol/openid-connect"
CLIENT_ID = "ragis-web"
REDIRECT_URI = "http://localhost:3000/api/auth/callback/keycloak"
ENV_FILE = Path(__file__).resolve().parents[2] / "deploy" / "compose" / ".env"


def load_env():
    values = {}
    for line in ENV_FILE.read_text(encoding="utf-8").splitlines():
        if line and not line.startswith("#") and "=" in line:
            key, value = line.split("=", 1)
            values[key.strip()] = value.strip()
    return values


def totp(secret: str, period: int = 30, digits: int = 6) -> str:
    counter = struct.pack(">Q", int(time.time()) // period)
    digest = hmac.new(secret.encode("utf-8"), counter, hashlib.sha1).digest()
    offset = digest[-1] & 0x0F
    code = (struct.unpack(">I", digest[offset:offset + 4])[0] & 0x7FFFFFFF) % (10 ** digits)
    return str(code).zfill(digits)


class LocalhostCookiePolicy(http.cookiejar.DefaultCookiePolicy):
    """Browsers treat http://localhost as a secure context and send Secure cookies; mirror that."""

    def return_ok_secure(self, cookie, request):
        host = urllib.parse.urlparse(request.get_full_url()).hostname
        return host == "localhost" or super().return_ok_secure(cookie, request)


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None


def form_action(page: str) -> str:
    match = re.search(r'<form[^>]*action="([^"]+)"', page)
    if not match:
        raise SystemExit("Unexpected Keycloak page (no form found). Is a required action pending?")
    return html.unescape(match.group(1))


def main():
    username = sys.argv[1] if len(sys.argv) > 1 else "hotel.manager"
    env = load_env()
    verifier = secrets.token_urlsafe(48)
    challenge = base64.urlsafe_b64encode(hashlib.sha256(verifier.encode()).digest()).rstrip(b"=").decode()

    jar = http.cookiejar.CookieJar(policy=LocalhostCookiePolicy())
    browser = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar))
    no_redirect = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar), NoRedirect)

    auth_url = KEYCLOAK + "/auth?" + urllib.parse.urlencode({
        "client_id": CLIENT_ID, "response_type": "code", "scope": "openid", "redirect_uri": REDIRECT_URI,
        "state": secrets.token_urlsafe(16), "code_challenge": challenge, "code_challenge_method": "S256"})
    login_page = browser.open(auth_url).read().decode()

    data = urllib.parse.urlencode({"username": username, "password": env["RAGIS_TEST_USER_PASSWORD"]}).encode()
    otp_page = browser.open(form_action(login_page), data).read().decode()
    if "otp" not in otp_page.lower():
        raise SystemExit("Login failed: no OTP step reached (check username/password).")

    data = urllib.parse.urlencode({"otp": totp(env["RAGIS_TEST_OTP_SECRET"])}).encode()
    try:
        no_redirect.open(form_action(otp_page), data)
        raise SystemExit("OTP step did not redirect back to the client.")
    except urllib.error.HTTPError as redirect:
        location = redirect.headers.get("Location", "")
    code = urllib.parse.parse_qs(urllib.parse.urlparse(location).query).get("code", [None])[0]
    if not code:
        raise SystemExit("No authorization code returned.")

    data = urllib.parse.urlencode({
        "grant_type": "authorization_code", "code": code, "redirect_uri": REDIRECT_URI, "client_id": CLIENT_ID,
        "client_secret": env["RAGIS_WEB_CLIENT_SECRET"], "code_verifier": verifier}).encode()
    tokens = json.loads(urllib.request.urlopen(KEYCLOAK + "/token", data).read())
    print(tokens["access_token"])


if __name__ == "__main__":
    main()
