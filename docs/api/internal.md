# Bookstore internal API

| Property | Value |
|---|---|
| Last checked | 2026-12-13 |
| Order and Inventory contract review | Pending |
| Public API | [public.md](public.md) |

These are service-to-service endpoints. Gateway does not forward them: public
`/internal/...` requests return 404 ROUTE_NOT_FOUND. Service hostnames below are
Docker network names. The conventions and error-body shape from
[public.md](public.md#1-general-conventions) apply unless stated otherwise.

## Contents

- [1. Deployment security boundary](#1-deployment-security-boundary)
- [2. Endpoint summary](#2-endpoint-summary)
- [3. Validate access token](#3-validate-access-token)
- [4. Reserve stock](#4-reserve-stock)
- [5. Confirm or release a reservation](#5-confirm-or-release-a-reservation)
- [6. Simulated payment](#6-simulated-payment)
- [7. Health endpoints](#7-health-endpoints)
- [8. Implementation references](#8-implementation-references)

## 1. Deployment security boundary

Gateway's route restriction is not separate authentication on each internal
endpoint. The business services trust the network and the identity headers that
Gateway sets.

| Fact | Consequence |
|---|---|
| The development Compose publishes Catalog on `127.0.0.1:8081` and Inventory on `127.0.0.1:8082` by default (host ports can be overridden in `.env`). | These services can be called directly from the same computer, without Gateway. |
| Their admin handlers trust `X-User-Role: ADMIN`. | A local caller can send that header and bypass the Gateway token check. |
| Binding to localhost limits remote access. | It does not authenticate local callers. |
| Inventory's internal reservation routes rely on the trusted network. | They have no Gateway authentication of their own. |

**For demo and production deployment, remove the Catalog and Inventory host
port mappings.**

| Deployment rule | Purpose |
|---|---|
| Keep business services on the trusted private network. | Only trusted backend services can reach them. |
| Expose only the intended Gateway entry point. | Every external request passes the token check. |
| Run service health checks within that network. | Health checks do not require published service ports. |

This is a deployment requirement; the current development mappings have not been
changed by this documentation.

## 2. Endpoint summary

| Service | Method | Path | Caller | Purpose |
|---|---|---|---|---|
| Auth | POST | `/internal/auth/validate` | Gateway | Resolve an access token to a verified identity. |
| Inventory | POST | `/internal/reservations` | Order | Reserve stock. |
| Inventory | PUT | `/internal/reservations/{orderId}/confirm` | Order | Consume held stock. |
| Inventory | PUT | `/internal/reservations/{orderId}/release` | Order | Release held stock. |
| Order | POST | `/internal/payments` | Order (simulator) | Simulate payment. |

## 3. Validate access token

**Method and path:** `POST /internal/auth/validate`  
**Access:** Gateway to Auth on the trusted backend network.

**Request fields**

`token`: required raw access token.

**Request example**

```http
POST http://auth:8083/internal/auth/validate
```

```json
{"token":"<access-token>"}
```

**Success response: 200 OK**

Response: 200.

```json
{"userId":7,"role":"CUSTOMER"}
```

Auth resolves the user's current role rather than trusting a role inside the
client token.

**Errors**

| Status/code | Meaning |
|---|---|
| 400 INVALID_INPUT | Malformed JSON or missing/incorrectly typed token. |
| 401 UNAUTHENTICATED | Invalid, unknown, expired or revoked access token, or missing user. |
| 415 UNSUPPORTED_MEDIA_TYPE | JSON content type missing/unsupported. |
| 503 SERVICE_UNAVAILABLE | Auth database unavailable. |

## 4. Reserve stock

**Method and path:** `POST /internal/reservations`  
**Access:** Order to Inventory on the trusted backend network.

**Request fields**

Required: positive `orderId` and nonempty `items`; each item has positive `bookId` and `quantity`.

**Request example**

```http
POST http://inventory:8082/internal/reservations
```

```json
{"orderId":101,"items":[{"bookId":27,"quantity":2}]}
```

**Success response: 200 OK**

Response: 200.

```json
{"orderId":101,"status":"HELD"}
```

| Property | Behavior |
|---|---|
| Transaction | Reservation of multiple lines is transactional. |
| Partial shortage | If a line cannot be reserved, the transaction rolls back rather than leaving earlier lines held. |
| Order ID | Identifies the reservation; a second reservation for the same order is rejected. |

**Errors**

| Status/code | Meaning |
|---|---|
| 400 INVALID_INPUT | Invalid IDs/quantities, empty items or duplicate book IDs. |
| 404 STOCK_NOT_FOUND | A stock record is missing. |
| 409 OUT_OF_STOCK | Insufficient available stock. |
| 409 DUPLICATE_ID | A reservation already exists for that order ID. |
| 503 SERVICE_UNAVAILABLE | Database/unexpected persistence failure. |

## 5. Confirm or release a reservation

**Method and path:** `PUT /internal/reservations/{orderId}/confirm` or `PUT /internal/reservations/{orderId}/release`  
**Access:** Order to Inventory on the trusted backend network.

**Request fields**

Path `orderId`: the reservation's order ID. No request body.

**Request example**

```http
PUT http://inventory:8082/internal/reservations/101/confirm
```

```http
PUT http://inventory:8082/internal/reservations/101/release
```

**Success response: 200 OK**

| Operation | Request | Success response | Stock effect |
|---|---|---|---|
| Confirm | `PUT /internal/reservations/101/confirm`, no body | `{"orderId":101,"status":"CONFIRMED"}` | Held copies are consumed: `onHand` and held both decrease. |
| Release | `PUT /internal/reservations/101/release`, no body | `{"orderId":101,"status":"RELEASED"}` | Held copies become available again. |

Both operations act only on a reservation that is still HELD.

**Errors**

| Status/code | Meaning |
|---|---|
| 400 INVALID_INPUT | Order ID cannot be parsed. |
| 404 RESERVATION_NOT_FOUND | No reservation exists for that order. |
| 409 CONFLICT | The reservation is no longer HELD (terminal-state transition). |
| 503 SERVICE_UNAVAILABLE | Inventory database/unexpected persistence failure. |

## 6. Simulated payment

**Method and path:** `POST /internal/payments`  
**Access:** Order on the trusted backend network.

**Request fields**

Required: positive `orderId` and nonnegative `amountInCentimes`.

**Request example**

```http
POST http://order:8084/internal/payments
```

```json
{"orderId":101,"amountInCentimes":24000}
```

**Success response: 200 OK**

| Outcome | Status | Response |
|---|---|---|
| Approved | 200 | `{"orderId":101,"status":"APPROVED","reference":"PAY-101"}` |
| Refused | 200 | `status` is REFUSED; `reference` may be omitted. |

| Property | Value |
|---|---|
| Request amount field | `amountInCentimes` (not the guide's proposed `totalInCentimes`). |
| Refusal rule | Amounts above the threshold are refused. Default threshold: 1000000 centimes, configurable with `PAYMENT_REFUSE_ABOVE_CENTIMES`. |
| Location | Runs inside the Order process unless `PAYMENT_URL` points elsewhere. |

**Errors**

| Status/code | Meaning |
|---|---|
| 400 INVALID_INPUT | Malformed body, missing fields, invalid orderId or negative amount. |
| 500 INTERNAL_ERROR | Unexpected simulator failure. Payment refusal itself is a 200 response. |

## 7. Health endpoints

| Endpoint inside Docker | Check | Response |
|---|---|---|
| `gateway:8080/health` | Gateway process responds. | 200, empty body. |
| `auth:8083/health` | Auth database connection. | 200 or 503, empty body. |
| `catalog:8081/health` | Catalog database connection. | 200 or 503, empty body. |
| `inventory:8082/health` | Inventory database connection. | 200 or 503, empty body. |
| `order:8084/health` | Order database connection validity. | 200 `{"status":"UP"}` or 503 `{"status":"DOWN"}`. |

| Rule | Consequence |
|---|---|
| Gateway's public `GET /health` does not aggregate the health of other services. | A 200 from Gateway does not mean every service is healthy. |
| Gateway does not route a public health URL for each service. | Check downstream health endpoints from the backend network or the deployment environment (Compose health checks, deployment script). |

## 8. Implementation references

| Topic | Source |
|---|---|
| Token validation | [AuthHandler.java](../../auth-service/src/main/java/com/bookstore/auth/api/AuthHandler.java) |
| Reservations and stock errors | [InventoryHandler.java](../../inventory-service/src/main/java/com/bookstore/inventory/api/InventoryHandler.java) |
| Simulated payment | [PaymentHandler.java](../../order-service/src/main/java/com/bookstore/order/api/PaymentHandler.java) |
| Compose addresses, ports and health checks | [compose.yaml](../../compose.yaml) |
