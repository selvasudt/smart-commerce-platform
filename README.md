# 🛒 Smart Commerce Platform

A **production-grade e-commerce backend** built with Java Spring Boot microservices architecture, featuring event-driven communication, semantic search, and distributed system design patterns.

## 📐 Architecture Diagram

```mermaid
graph TB
    Client["🌐 Client"] --> GW["🚪 API Gateway<br/>:8080<br/>Rate Limiting • Circuit Breaker"]
    
    GW --> US["👤 User Service<br/>:8081<br/>JWT Auth • BCrypt"]
    GW --> CS["📦 Catalog Service<br/>:8082<br/>Product CRUD • Caching"]
    GW --> SS["🔍 Search Service<br/>:8083<br/>pgvector • Semantic Search"]
    GW --> CRS["🛒 Cart Service<br/>:8084<br/>Redis • Real-time"]
    GW --> OS["📋 Order Service<br/>:8085<br/>Event-Driven Lifecycle"]
    
    CS -->|"Product Events"| K["📨 Apache Kafka<br/>Event Bus"]
    OS -->|"Order Events"| K
    K -->|"Index Products"| SS
    K -->|"Payment Events"| OS
    
    US --> PG[("🐘 PostgreSQL<br/>user_service schema")]
    CS --> PG2[("🐘 PostgreSQL<br/>catalog_service schema")]
    SS --> PGV[("🐘 PostgreSQL + pgvector<br/>search_service schema")]
    OS --> PG3[("🐘 PostgreSQL<br/>order_service schema")]
    
    CRS --> RD[("⚡ Redis<br/>Cart • Cache • Tokens")]
    CS -.-> RD
    US -.-> RD
    OS -.-> RD
    GW -.-> RD
    
    CRS -.->|"REST + 🔄 Circuit Breaker"| CS
    OS -.->|"REST + 🔄 Circuit Breaker"| CRS

    style GW fill:#4A90D9,color:#fff
    style K fill:#E8742D,color:#fff
    style RD fill:#DC382D,color:#fff
    style PG fill:#336791,color:#fff
    style PG2 fill:#336791,color:#fff
    style PGV fill:#336791,color:#fff
    style PG3 fill:#336791,color:#fff
```

## 🏗️ Tech Stack

| Component | Technology | Purpose |
|-----------|-----------|---------|
| **Language** | Java 21 | Core language with virtual threads support |
| **Framework** | Spring Boot 3.4.x | Microservices framework |
| **API Gateway** | Spring Cloud Gateway | Routing, rate limiting, circuit breaker |
| **Database** | PostgreSQL 16 | Primary data store with per-service schemas |
| **Vector Search** | pgvector | Semantic similarity search with HNSW index |
| **Cache** | Redis 7 | Caching, sessions, cart storage, rate limiting |
| **Messaging** | Apache Kafka (KRaft) | Event-driven async communication |
| **Security** | Spring Security + JWT | Production-grade authentication |
| **Resilience** | Resilience4j | Circuit breaker, retry, rate limiter |
| **Build** | Maven (multi-module) | Dependency management |
| **Containers** | Docker + Docker Compose | Local deployment |

## 🎯 Services Overview

### 1. API Gateway (`:8080`)
- Routes requests to downstream services
- **Redis-backed rate limiting** (token bucket: 20 req/s burst 40)
- **Circuit breaker** per route with fallback responses
- **Distributed tracing** — generates/propagates `X-Trace-Id` and `X-Correlation-Id`
- CORS configuration

### 2. User Service (`:8081`)
- **Production-grade JWT authentication**
  - Access tokens (15 min TTL, HMAC-SHA256)
  - Refresh tokens (7 day TTL, stored in Redis)
  - Token blacklisting on logout
- Password hashing with **BCrypt (strength 12)**
- Role-based access control (`ROLE_USER`, `ROLE_ADMIN`)
- User profile CRUD

### 3. Catalog Service (`:8082`)
- Product & Category CRUD with **PostgreSQL**
- **Redis caching** with configurable TTLs (products: 15 min, categories: 1 hr)
- **Cache invalidation** on create/update/delete
- Pagination, filtering (category, price range, tags), sorting
- **Kafka producer** — publishes product lifecycle events for search indexing

### 4. Search Service (`:8083`)
- **Semantic search** using pgvector with cosine similarity
- **Hybrid search** — combines vector similarity (70%) + keyword relevance (30%)
- **Keyword search** — PostgreSQL full-text search with `ts_rank`
- **HNSW index** for fast approximate nearest neighbor search
- **Product recommendations** — find similar products by embedding distance
- **Kafka consumer** — auto-indexes products from catalog events
- Dead Letter Queue for failed event processing

### 5. Cart Service (`:8084`)
- **Redis hash storage** — ultra-low latency cart operations
- Cart TTL: 30 days
- Product enrichment from Catalog Service (with circuit breaker fallback)
- Add/update/remove items, clear cart

### 6. Order Service (`:8085`)
- **Event-driven order lifecycle**: `CREATED → PROCESSING → PAYMENT_PENDING → COMPLETED/FAILED`
- **Idempotent order creation** via `X-Idempotency-Key` header (Redis + DB)
- **Mock payment processor** — simulates 90% success / 10% failure with random delay
- **Kafka events**: OrderCreated → PaymentProcessed → OrderCompleted
- **Dead Letter Queue** with 3 retries and exponential backoff
- Order history with status audit trail

## 🔧 Design Patterns & Trade-offs

### Patterns Used
| Pattern | Implementation |
|---------|---------------|
| **API Gateway** | Spring Cloud Gateway — single entry point |
| **Circuit Breaker** | Resilience4j — prevents cascade failures |
| **Event-Driven** | Kafka — async communication between services |
| **CQRS-lite** | Catalog writes → Kafka → Search reads |
| **Idempotency** | Redis + DB key check for order creation |
| **Token Bucket** | Redis-backed rate limiting at gateway |
| **Dead Letter Queue** | Failed Kafka events routed to DLQ topics |
| **Database per Service** | Separate PostgreSQL schemas per service |

### Trade-offs
| Decision | Trade-off |
|----------|-----------|
| Single PostgreSQL instance | Simplicity vs isolation. In production, use separate instances |
| Redis for carts | Speed vs durability. TTL prevents stale data |
| Mock embeddings | Simplicity vs accuracy. Replace with real ML model in production |
| Eventual consistency | Speed vs strict consistency. Acceptable for search indexing |
| JWT shared secret | Simplicity vs security. In production, use asymmetric keys (RSA) |

## 📈 Scaling Strategy

```
                    Load Balancer
                         │
              ┌──────────┼──────────┐
              ▼          ▼          ▼
         Gateway-1  Gateway-2  Gateway-3
              │          │          │
    ┌─────────┼──────────┼──────────┼─────────┐
    ▼         ▼          ▼          ▼         ▼
 User-1    Cat-1     Search-1   Cart-1    Order-1
 User-2    Cat-2     Search-2   Cart-2    Order-2
    │         │          │          │         │
    ▼         ▼          ▼          ▼         ▼
PG Primary  PG Primary  PG+pgvec  Redis    PG Primary
PG Replica  PG Replica            Cluster  PG Replica
```

- **Horizontal scaling**: Each service can be independently scaled
- **Database**: PostgreSQL read replicas for read-heavy services (Catalog, Search)
- **Redis Cluster**: For cart and caching at scale
- **Kafka partitions**: Increase partitions for higher throughput
- **Connection pooling**: HikariCP configured per service

## 🚀 Getting Started

### Prerequisites
- Docker & Docker Compose
- Java 21 (for local development)
- Maven 3.9+ (for local development)
- Python 3.8+ (for load testing)

### Run with Docker Compose

```bash
# Clone and navigate to project
cd smart-commerce-platform

# Start all services
docker-compose up --build -d

# Check service health
docker-compose ps

# View logs
docker-compose logs -f api-gateway
docker-compose logs -f order-service
```

### Run Locally (Development)

```bash
# 1. Start infrastructure only
docker-compose up -d postgres redis kafka

# 2. Build common module
cd common && mvn install -DskipTests && cd ..

# 3. Run each service (separate terminals)
cd user-service && mvn spring-boot:run
cd catalog-service && mvn spring-boot:run
cd search-service && mvn spring-boot:run
cd cart-service && mvn spring-boot:run
cd order-service && mvn spring-boot:run
cd api-gateway && mvn spring-boot:run
```

## 📡 Sample API Requests

### Authentication
```bash
# Register
curl -X POST http://localhost:8080/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{"name": "John Doe", "email": "john@example.com", "password": "SecurePass123!"}'

# Login
curl -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email": "john@example.com", "password": "SecurePass123!"}'

# Refresh Token
curl -X POST http://localhost:8080/api/v1/auth/refresh \
  -H "Content-Type: application/json" \
  -d '{"refreshToken": "<refresh_token>"}'

# Get Current User
curl http://localhost:8080/api/v1/users/me \
  -H "Authorization: Bearer <access_token>"
```

### Catalog
```bash
# Create Category
curl -X POST http://localhost:8080/api/v1/categories \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer <token>" \
  -d '{"name": "Electronics", "description": "Electronic devices and accessories"}'

# Create Product
curl -X POST http://localhost:8080/api/v1/products \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer <token>" \
  -d '{
    "name": "MacBook Pro 16",
    "description": "Apple MacBook Pro 16-inch with M3 Pro chip, 18GB RAM, 512GB SSD",
    "price": 2499.99,
    "categoryId": 1,
    "tags": ["laptop", "apple", "premium"],
    "stockQuantity": 50,
    "sku": "MBP-16-M3PRO"
  }'

# List Products (with filtering)
curl "http://localhost:8080/api/v1/products?page=0&size=10&sortBy=price&sortDir=ASC&minPrice=100&maxPrice=3000"

# Get Single Product
curl http://localhost:8080/api/v1/products/1
```

### Search
```bash
# Semantic Search
curl "http://localhost:8080/api/v1/search?q=powerful+laptop+for+coding&type=semantic&limit=5"

# Hybrid Search
curl "http://localhost:8080/api/v1/search?q=wireless+headphones&type=hybrid&limit=10"

# Keyword Search
curl "http://localhost:8080/api/v1/search?q=MacBook&type=keyword&limit=5"

# Recommendations
curl "http://localhost:8080/api/v1/search/recommend/1?limit=5"
```

### Cart
```bash
# Add to Cart
curl -X POST http://localhost:8080/api/v1/cart/items \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer <token>" \
  -d '{"productId": 1, "quantity": 2}'

# View Cart
curl http://localhost:8080/api/v1/cart \
  -H "Authorization: Bearer <token>"

# Update Quantity
curl -X PUT http://localhost:8080/api/v1/cart/items/1 \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer <token>" \
  -d '{"quantity": 3}'

# Remove Item
curl -X DELETE http://localhost:8080/api/v1/cart/items/1 \
  -H "Authorization: Bearer <token>"
```

### Orders
```bash
# Create Order (idempotent)
curl -X POST http://localhost:8080/api/v1/orders \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer <token>" \
  -H "X-Idempotency-Key: unique-key-123" \
  -d '{"shippingAddress": "123 Main St, City, State 12345", "notes": "Leave at door"}'

# Get Order
curl http://localhost:8080/api/v1/orders/1 \
  -H "Authorization: Bearer <token>"

# Get Order Status
curl http://localhost:8080/api/v1/orders/1/status \
  -H "Authorization: Bearer <token>"

# List My Orders
curl "http://localhost:8080/api/v1/orders?page=0&size=10" \
  -H "Authorization: Bearer <token>"
```

## 🧪 Load Testing

```bash
cd load-test

# Basic test (10 users, 30 seconds)
python load_test.py

# Heavy load test
python load_test.py --users 50 --duration 60

# Custom API Gateway URL
python load_test.py --base-url http://your-gateway:8080 --users 20 --duration 45
```

## 📂 Project Structure

```
smart-commerce-platform/
├── pom.xml                     # Parent POM (multi-module)
├── docker-compose.yml          # Full stack deployment
├── infrastructure/
│   └── init-db.sql             # PostgreSQL schema initialization
├── common/                     # Shared library
│   └── src/.../common/
│       ├── config/             # JWT, Kafka, Tracing, Jackson
│       ├── dto/                # API DTOs (Request/Response)
│       ├── event/              # Kafka event classes
│       ├── exception/          # Global exception handling
│       └── util/               # Embedding generator, Security utils
├── api-gateway/                # Spring Cloud Gateway
├── user-service/               # Auth + User management
├── catalog-service/            # Product + Category CRUD
├── search-service/             # pgvector semantic search
├── cart-service/               # Redis-backed cart
├── order-service/              # Event-driven orders
└── load-test/                  # Python load tester
```

## 🔍 Distributed Tracing

Every request flowing through the system carries:
- **`X-Trace-Id`**: Auto-generated at the API Gateway, propagated to all services
- **`X-Correlation-Id`**: Client-provided or auto-generated for request tracking

Log format includes trace context:
```
2025-01-15 10:30:45.123 [http-nio-8082-exec-1] INFO  [service=catalog-service traceId=a1b2c3d4e5f6 correlationId=uuid-here] ...
```

## ⚖️ Non-Functional Requirements

| Requirement | Implementation |
|------------|----------------|
| **Low Latency** | Redis caching (< 50ms cached reads), Redis cart (< 20ms) |
| **High Throughput** | Kafka async processing, connection pooling |
| **Fault Tolerance** | Circuit breaker, retry with backoff, DLQ |
| **Idempotency** | Redis + DB check for order creation |
| **Rate Limiting** | Token bucket at API Gateway (20 req/s/IP) |
| **Eventual Consistency** | Kafka events for search indexing |
| **Security** | JWT with refresh tokens, BCrypt, role-based access |
| **Observability** | Distributed tracing, latency logging, health checks |

## 📜 License

MIT License — feel free to use for learning and portfolio purposes.
