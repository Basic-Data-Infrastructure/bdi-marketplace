---
owner: MARKETPLACE
lastUpdate: 2026-12-07
status: Proposed
---

# TDR-MARKETPLACE-0096: eHerkenning Step-Up Trusts the Stack's Own Realm, Pinned to Issuer and Client

*Date: 2026-11-17*  
*Status: Proposed*  
*Deciders: Omar Adham, Aliaksei Lizunou*

## Context and Problem Statement

ADR-00014 (BDI Core) has asr-service verify
a short-lived signed token carrying the eHerkenning claims before trusting any of them. Which key a production broker
signs with is ticket KEYC-1192's to decide (an external tracker). Until it is decided, the token comes from the stack's own
asr-participant realm: the participant portal (client `asr-frontend`) logs the user in through the eHerkenning broker,
and the realm copies the brokered claims into that client's access token (session-note mappers) and signs it.

dev, tst and the Preview trust the committed dev realm key, whose private half is committed too: acceptable for
simulated data only. acc holds real member data, so COMP-2350 has it trust acc's own realm key, whose private half
exists only in acc's Keycloak. Two weaknesses came with a first cut that trusted a committed PEM copy of that key:

1. **A realm key signs every client's tokens.** Signature, `aud`, `exp` and `iat` alone accept a token from any client
   of the realm that has the `asr-service` audience. Anyone who can configure the realm, or who holds a client secret,
   can add a hardcoded-claim mapper (`kvk=<a member's KvK>`, `loa=loa3`, `represents=true`) to some other client and
   get a "KvK number confirmed" token.
2. **acc's realm pins no key.** A realm re-import, a reset or a key rotation silently invalidates a committed copy,
   and step-up on acc fails at runtime while every check stays green.

## Considered Options

### Option 1: Committed PEM of acc's realm key, no origin check
- **Description**: The first cut of COMP-2350.
- **Pros**: No network dependency; same mechanism as dev.
- **Cons**: Both weaknesses above.

### Option 2: The realm's JWKS endpoint, with issuer and authorized party pinned
- **Description**: A stack opts in with `eherkenning.token.trust-own-realm=true` (`EHERKENNING_TOKEN_TRUST_OWN_REALM`,
  acc only). The prod profile requires `iss` = `${quarkus.oidc.auth-server-url}` (the stack's own asr-participant realm)
  and `azp` = `asr-frontend`, and the trusted key set is the JWKS at that same issuer +
  `/protocol/openid-connect/certs`, so key source and issuer pin are one value. A verifier built from a key set refuses
  to exist without both pins. Only RS256 is accepted.
- **Pros**: Follows key rotation and realm re-creation without a code change; no key copy to go stale or to be
  swapped for another committed key. Tokens from other clients and other realms are refused.
- **Cons**: asr-service fetches the key set over the network (it already does OIDC discovery against the same host).
  Someone who can edit the `asr-frontend` client's own mappers can still mint a token; see Consequences.

### Option 2b: A prod-profile default of the own realm's JWKS
- **Description**: Make the own realm's JWKS the `%prod` default, with the simulated-data stacks overriding it with the
  dev PEM.
- **Pros**: No acc-specific setting at all.
- **Cons**: Production runs the prod profile too, and would start trusting its own realm's keys, contradicting
  "production unchanged until KEYC-1192". Rejected in favour of an explicit opt-in.

### Option 3: Additionally require a brokered-login marker
- **Description**: Also require proof that the login went through the eHerkenning broker (`identity_provider` claim
  or a broker-specific `acr`).
- **Pros**: Narrows the forgery path further.
- **Cons**: acc's realm configuration for the real step-up is not in the repository yet (COMP-2160), so the marker's
  name and value cannot be pinned or tested today; a realm admin could add the marker mapper as easily as the claims.

## Decision Outcome

**Chosen option**: Option 2.

### Rationale

Pinning `iss` and `azp` closes the cheap forgery paths (another client, another realm) at no cost: the step-up token
is always `asr-frontend`'s access token from the stack's own realm. The JWKS endpoint removes the committed copy, and
with it both the drift failure and the risk of a wrong committed key passing a "not the dev key" test. Option 3 adds
little against the remaining attacker, a realm admin, and cannot be pinned before COMP-2160.

### Consequences
- **Positive**: acc refuses tokens from any client other than `asr-frontend` and any issuer other than its own
  asr-participant realm. A key rotation on acc needs no code change.
- **Negative**: A realm administrator on acc (including the `asr-service-admin` service account, which holds
  `manage-clients`) can still mint a valid token by editing `asr-frontend`'s mappers. Trusting a Keycloak realm means
  trusting its administrators; KEYC-1192's broker-signed token is what removes that.
- **Neutral**: dev, tst and the Preview keep the committed dev PEM, now with the same issuer and `azp` checks. `%dev`
  and `%test` leave the origin unchecked.
- **Safe by default**: `infrastructure/azure-cluster/envs/asr-env-contract.sh` allows the dev key only on the listed
  simulated-data environments and the own-realm flag only on acc; any other environment (a new one, or production)
  must carry neither and so trusts no token. The chart's default sets neither.
- **Operational**: the key-set fetch has 2 s connect / 3 s read timeouts, refetches at most once a minute on an
  unknown `kid`, keeps the last good key set for 4 h through a failed refresh, and runs outside the step-up
  transaction. An unreachable key set answers 503 (`EHerkenningKeySourceUnavailableException`), not the 400 of a
  rejected token.

## Implementation Plan

1. **Phase 1** (COMP-2350): `EHerkenningTokenVerifier` gains `ExpectedOrigin`, a key-set resolver and an RS256
   constraint; `EHerkenningTokenVerifierProducer` derives the JWKS from the issuer under `trust-own-realm`;
   `%prod.eherkenning.token.expected-issuer` / `expected-authorized-party` are set; acc sets
   `EHERKENNING_TOKEN_TRUST_OWN_REALM=true`. The ASR env contract moves to
   `infrastructure/azure-cluster/envs/asr-env-contract.sh`, safe by default.
2. **Phase 2** (COMP-2160): with acc's step-up realm configuration in the repository, reconsider Option 3.
3. **Phase 3** (KEYC-1192): a production broker's own signing key supersedes this TDR.

## Related Documents

- ADR-00014 (BDI Core): claim-verification
  provider seam and eHerkenning
- The association's ASR deployment procedures: `EHERKENNING_TOKEN_PUBLIC_KEY_LOCATION`

## Status History

| Date | Status | Notes |
|------|--------|-------|
| 2026-11-17 | Proposed | From the review of PR #1260 (COMP-2350) |
| 2026-11-17 | Proposed | Second review: opt-in flag instead of a literal JWKS URL, safe-by-default contract, RS256, bounded fetch |
