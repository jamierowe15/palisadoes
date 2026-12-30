#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Jamie Rowe
# SPDX-License-Identifier: MIT
"""Drives the running platform like a customer, a teller and a saboteur, and checks the money after each step."""
import json
import subprocess
import sys
import time
import urllib.error
import urllib.request
import uuid

LEDGER, PAYMENTS, CHAIN = "http://localhost:8081", "http://localhost:8082", "http://localhost:8083"
RUN = uuid.uuid4().hex[:8]
WALLET = "0x" + uuid.uuid4().hex + "0" * 8
results = []


def token(user):
    return subprocess.run(["scripts/token.sh", ".run/jwt.pem", user, "read write"],
                          capture_output=True, text=True, check=True).stdout.strip()


TOKENS = {user: token(user) for user in ("maker", "checker")}


def call(method, url, body=None, user="maker", headers=None):
    """Returns (status, body). Never raises for an HTTP error, because errors are part of what is tested."""
    raw = body.encode() if isinstance(body, str) else json.dumps(body).encode() if body is not None else None
    request = urllib.request.Request(url, raw, method=method, headers={
        "Authorization": f"Bearer {TOKENS[user]}",
        "Content-Type": "application/xml" if isinstance(body, str) else "application/json", **(headers or {})})
    try:
        with urllib.request.urlopen(request, timeout=20) as response:
            text = response.read().decode()
            return response.status, json.loads(text) if text else None
    except urllib.error.HTTPError as error:
        return error.code, error.read().decode()
    except (urllib.error.URLError, ConnectionError, TimeoutError) as error:
        return 0, str(error)


def wait(what, condition, seconds=120):
    last = None
    deadline = time.time() + seconds
    while time.time() < deadline:
        last = condition()
        if last:
            return last
        time.sleep(1)
    raise AssertionError(f"Timed out waiting for {what}")


def read(url, seconds=90):
    """The body of a successful answer. Waits for one, because a service that was just killed needs time to start."""
    deadline = time.time() + seconds
    while True:
        status, body = call("GET", url)
        if status == 200:
            return body
        if time.time() > deadline:
            raise AssertionError(f"{url} answered {status}: {str(body)[:120]}")
        time.sleep(1)


def compose(*arguments):
    subprocess.run(["docker", "compose", *arguments], check=True, capture_output=True)


def pay(name, amount, customer="Nadia Brown", user="maker"):
    return call("POST", f"{PAYMENTS}/payments",
                {"account": f"ACC-{RUN}", "customer": customer, "wallet": WALLET, "amount": amount},
                user, {"Idempotency-Key": f"{RUN}-{name}"})


def state(name):
    status, body = call("GET", f"{PAYMENTS}/payments/{RUN}-{name}")
    return body["state"] if status == 200 else None


def until(name, wanted, seconds=120):
    return wait(f"{name} to be {wanted}, last {state(name)}", lambda: state(name) == wanted, seconds)


def balance():
    return read(f"{LEDGER}/accounts/ACC-{RUN}")["balance"]


def supply():
    return read(f"{CHAIN}/supply")


def toxic(enabled):
    urllib.request.urlopen(urllib.request.Request(
        "http://localhost:8474/proxies/chain", json.dumps({"enabled": enabled}).encode(), method="POST",
        headers={"Content-Type": "application/json", "User-Agent": "lab"}), timeout=10).read()


def step(title):
    def register(function):
        started = time.time()
        try:
            function()
            results.append((True, title, time.time() - started, ""))
        except Exception as error:  # noqa: BLE001 - every failure belongs in the report
            results.append((False, title, time.time() - started, f"{type(error).__name__}: {error}"))
        ok, _, took, detail = results[-1]
        print("✅" if ok else "❌", title, f"({took:.0f}s)", detail, flush=True)
        return function
    return register


@step("A deposit becomes tokens")
def deposit():
    assert call("PUT", f"{LEDGER}/accounts/ACC-{RUN}",
                {"owner": "Nadia Brown", "wallet": WALLET, "deposit": 5_000_000})[0] == 200
    before = supply()["contract"]
    assert pay("first", 12_500)[0] == 202
    until("first", "SETTLED")
    assert balance() == 5_000_000 - 12_500
    assert supply()["contract"] == before + 12_500


@step("Sending the same payment again changes nothing")
def repeat():
    before = balance()
    for _ in range(5):
        assert pay("first", 12_500)[0] == 202
    assert pay("first", 99)[0] == 422, "same id with another amount must be refused"
    time.sleep(3)
    assert balance() == before


@step("A sanctioned name is stopped before any money moves")
def sanctions():
    before = balance()
    pay("bad", 100, customer="BLACKWATER, Víktor")
    until("bad", "REJECTED")
    assert balance() == before


@step("Too little money is a clean refusal")
def overdraft():
    pay("poor", 900_000_00)
    wait("approval", lambda: state("poor") == "WAITING_FOR_APPROVAL")
    call("POST", f"{PAYMENTS}/payments/{RUN}-poor/approval", user="checker")
    until("poor", "REJECTED")


@step("A large payment needs a second person")
def maker_checker():
    pay("large", 1_500_000)
    wait("approval", lambda: state("large") == "WAITING_FOR_APPROVAL")
    assert call("POST", f"{PAYMENTS}/payments/{RUN}-large/approval", user="maker")[0] == 403
    assert call("POST", f"{PAYMENTS}/payments/{RUN}-large/approval", user="checker")[0] == 200
    until("large", "SETTLED")


@step("Redemption: tokens burn, then the customer is paid")
def redemption():
    before, tokens = balance(), supply()["contract"]
    assert call("PUT", f"{LEDGER}/redemptions/{RUN}-r1", {"account": f"ACC-{RUN}", "amount": 2_500})[0] == 200
    wait("payout", lambda: read(f"{LEDGER}/redemptions/{RUN}-r1")["status"] == "PAID")
    assert balance() == before + 2_500
    assert supply()["contract"] == tokens - 2_500


@step("Redeeming more tokens than you hold is refused")
def bad_redemption():
    before = balance()
    call("PUT", f"{LEDGER}/redemptions/{RUN}-r2", {"account": f"ACC-{RUN}", "amount": 400_000_000})
    wait("refusal", lambda: read(f"{LEDGER}/redemptions/{RUN}-r2")["status"] == "BURN_FAILED")
    assert balance() == before


@step("Payments service killed mid-payment: the payment still settles once")
def crash():
    before, tokens = balance(), supply()["contract"]
    # Hold the chain connection shut, so the payment is certainly half done when the service dies.
    toxic(False)
    pay("crash", 1_000)
    wait("the hold", lambda: state("crash") == "HELD")
    compose("kill", "payments")
    toxic(True)
    compose("start", "payments")
    until("crash", "SETTLED", 180)
    assert balance() == before - 1_000
    assert supply()["contract"] == tokens + 1_000


@step("Gateway killed after signing: no double mint")
def gateway_crash():
    tokens = supply()["contract"]
    # Freeze two of the four validators. The mint is signed and sent, but no block can include it, so the gateway
    # certainly dies with the outcome unknown.
    compose("pause", "besu3", "besu4")
    try:
        time.sleep(2)
        pay("gateway", 1_100)
        until("gateway", "MINTING", 60)
        compose("kill", "gateway")
    finally:
        compose("unpause", "besu3", "besu4")
    compose("start", "gateway")
    until("gateway", "SETTLED", 240)
    assert supply()["contract"] == tokens + 1_100


@step("One of four validators stops: payments continue")
def one_validator():
    compose("stop", "besu4")
    pay("three", 1_200)
    until("three", "SETTLED", 120)


@step("Two stop: payments wait, and settle when one returns")
def two_validators():
    compose("stop", "besu3")
    time.sleep(3)
    pay("two", 1_300)
    time.sleep(15)
    assert state("two") != "SETTLED", "two of four validators must not be able to finalize"
    compose("start", "besu3", "besu4")
    until("two", "SETTLED", 240)


@step("Reconciliation finds exactly the one planted error")
def reconciliation():
    ledger = read(f"{LEDGER}/settlements")
    entries = "".join(
        f'<Ntry><Amt Ccy="CAD">{money["minor"] / 100 + (0.01 if ref == f"{RUN}-first" else 0):.2f}</Amt>'
        f"<CdtDbtInd>CRDT</CdtDbtInd><EndToEndId>{ref}</EndToEndId></Ntry>" for ref, money in ledger.items())

    def check():
        status, breaks = call("POST", f"{PAYMENTS}/reconciliations", f"<Document>{entries}</Document>")
        return status == 200 and [(b["reference"], b["kind"]) for b in breaks] == [(f"{RUN}-first", "AMOUNT_DIFFERS")]
    wait("the event index to catch up", check, 60)


@step("Contract, event index and ledger agree on the total")
def totals():
    wait("equal supply", lambda: supply()["contract"] == supply()["events"], 60)
    issued = read(f"{LEDGER}/accounts/TOKENS-ISSUED")["balance"]
    assert issued == supply()["contract"], f"ledger {issued}, chain {supply()['contract']}"


@step("Disaster recovery: a backup restores to the same books")
def restore():
    def psql(database, sql):
        return subprocess.run(["docker", "compose", "exec", "-T", "postgres", "psql", "-U", "palisadoes", "-XAtc", sql, database],
                              capture_output=True, text=True, check=True).stdout.strip()
    subprocess.run(["docker", "compose", "exec", "-T", "postgres", "sh", "-c",
                    "createdb -U palisadoes restored && pg_dump -U palisadoes -Fc ledger | pg_restore -U palisadoes -d restored --exit-on-error"],
                   check=True, capture_output=True)
    # Balances must equal the sum of their postings in the copy, and the copy must match the original.
    drift = "select count(*) from account a where balance <> (select coalesce(sum(amount), 0) from posting where account_id = a.id)"
    books = "select md5(string_agg(id || balance, ',' order by id)) from account"
    assert psql("restored", drift) == "0"
    assert psql("restored", books) == psql("ledger", books)


@step("The audit log is intact")
def audit():
    assert read(f"{LEDGER}/audit") == {"intact": True}


@step("One trace follows a payment across services")
def tracing():
    def spread():
        with urllib.request.urlopen("http://localhost:3200/api/search?limit=100&q=" + urllib.request.quote(
                '{resource.service.name="payments-service"} && {resource.service.name="ledger-service"}')) as response:
            return json.load(response).get("traces")
    wait("a shared trace", spread, 60)


with open(sys.argv[1] if len(sys.argv) > 1 else "/dev/null", "w", encoding="utf-8") as report:
    report.write("| Scenario | Time | |\n|---|---:|---|\n")
    for ok, title, took, detail in results:
        report.write(f"| {'✅' if ok else '❌'} {title} | {took:.0f} s | {detail.replace('|', '/')[:200]} |\n")
sys.exit(0 if all(ok for ok, *_ in results) else 1)
