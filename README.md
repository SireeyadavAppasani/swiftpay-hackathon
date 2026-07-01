# SwiftPay Real-Time Payment Ledger

SwiftPay is a resilient, scalable, and high-performance peer-to-peer (P2P) money transfer core fintech platform. The system is designed to handle high transaction volumes with strict consistency, sub-millisecond local latency caching, and built-in real-time auditing and analytics.

---

## 🏗️ Architecture & Component Overview

```mermaid
graph TD
    User([User Client]) -->|POST /v1/payments| Gateway[Service A: Transaction Gateway]
    Gateway -->|Check Idempotency & Balance| Redis[(Redis Cache)]
    Gateway -->|Persist Pending Request| PG_A[(PostgreSQL: Payments DB)]
    Gateway -->|Publish PaymentInitiated| Kafka{Apache Kafka}
    
    Kafka -->|Consume PaymentInitiated| Ledger[Service B: Ledger Service]
    Ledger -->|SELECT ... FOR UPDATE| PG_B[(PostgreSQL: Accounts & Ledger DB)]
    Ledger -->|Publish Completed/Failed| Kafka
    Ledger -->|Update Cache| Redis
    
    Kafka -->|Consume Status Events| Gateway
    Gateway -->|Update Status| PG_A
    
    Kafka -->|Consume PaymentCompleted| Analytics[Service C: Analytics Worker]
    Analytics -->|Log Aggregates| PG_C[(PostgreSQL: Analytics DB)]
```

### 1. Service A: Transaction Gateway (REST API)
- **Endpoint**: `POST /v1/payments` (accepts payment requests with `transactionId`, `senderId`, `receiverId`, `amount`, `currency`).
- **Idempotency**: Utilizes Redis key `idempotency:payment:<transactionId>` to ensure that identical payments aren't processed twice within a 24-hour window (returns HTTP 409 Conflict).
- **Balance Verification**: Checks the sender's balance against the Redis cache (`balance:<senderId>`). On a cache miss, it queries the Ledger Service over REST and populates the cache.
- **Asynchronous Execution (Saga Choreography)**: Saves the payment request with a `PENDING` status to PostgreSQL, emits a `PaymentInitiated` event to Kafka, and immediately returns HTTP 201 Created. Updates status to `COMPLETED` or `FAILED` upon consuming result events from Kafka.

### 2. Service B: Ledger Service (Consumer & Processor)
- **Kafka Listener**: Consumes `PaymentInitiated` events from Kafka.
- **Pessimistic Locking**: Acquires exclusive pessimistic write locks (`SELECT ... FOR UPDATE`) on the sender and receiver accounts.
- **Deadlock Prevention**: Automatically locks accounts in alphabetical/sorting order of their IDs. This ensures that mutual concurrent transfers (e.g. User A -> User B and User B -> User A) do not cause circular database deadlocks.
- **Atomic Operations**: Within a database transaction, checks the sender's balance, debits the sender, credits the receiver, saves dual audit log entries (`DEBIT`/`CREDIT`), updates the Redis balance cache, and commits the transaction.
- **Status Updates**: Emits a `PaymentCompleted` or `PaymentFailed` event to Kafka.
- **Reporting REST Endpoints**: 
  - `GET /v1/accounts/{accountId}/balance` (used for balance check & queries).
  - `GET /v1/accounts/{accountId}/history` (returns chronological transaction history for audit logs).

### 3. Service C: Analytics Worker (OLAP Integration)
- **OLAP Integration**: Consumes `PaymentCompleted` events from Kafka and writes them to a mock analytics table (`analytics_payment_volume`).
- **Real-Time Volume Monitoring Endpoint**: Exposes `GET /v1/analytics/volume` to provide aggregated counts, total transaction volumes, and breakdowns by currency.

---

## 🛠️ Resiliency and Non-Functional Features

1. **Consumer Retry Mechanism**: If the database is temporarily offline, the Ledger consumer retries processing the message up to 3 times with a 2-second delay. If the database remains unavailable, the message is routed to a Dead Letter Queue (DLQ) topic `payment-initiated-topic.DLQ`.
2. **Containerization**: Both services include production-grade multi-stage Dockerfiles. A central `docker-compose.yml` configures Zookeeper, Kafka, PostgreSQL, Redis, and builds the microservices with custom healthcheck readiness rules.
3. **API Standards**: Full Swagger/OpenAPI documentation is integrated. Once the services start, interactive UI consoles are available at:
   - **Transaction Gateway Docs**: `http://localhost:8080/swagger-ui/index.html`
   - **Ledger Service Docs**: `http://localhost:8081/swagger-ui/index.html`
4. **CI/CD Pipeline**: GitHub Actions workflow compiles the Java code, executes JUnit tests (using H2 in-memory databases and mocked services), and compiles the Docker images.

---

## 🚀 Getting Started

### 📋 Prerequisites
- **Java 21 JDK**
- **Docker & Docker Compose**
- **PowerShell** (for verification runner)
- **k6** (for load testing)

### 1. Build and Run the Stack
Run Docker Compose in the root directory to download resources and build the microservices:
```bash
docker-compose up --build -d
```
Check status until all containers are healthy:
```bash
docker-compose ps
```

### 2. Verify System Functionality
We have provided an automated validation test script `verify.ps1`. Execute it inside PowerShell to test valid transfers, cache hits, asynchronous Kafka updates, idempotency checks, and insufficient fund rejections:
```powershell
.\verify.ps1
```

### 3. Load Testing (250 TPS)
To run a load test at 250 TPS using the constant-arrival-rate executor:
```bash
k6 run load-test.js
```

#### Capturing PCAP Trace of the Load Test
To capture the PCAP trace of network traffic going to the transaction gateway on port 8080 during the load test, you can run the following command (on Linux or inside the Docker host VM):
```bash
sudo tcpdump -i any port 8080 -w load_test_traffic.pcap
```
Or using tshark/Wireshark on Windows:
```powershell
tshark -i 1 -f "tcp port 8080" -w load_test_traffic.pcap
```
