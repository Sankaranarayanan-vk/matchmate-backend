# MatchMate - Matchmaking Platform Backend

> Built MatchMate, a Spring Boot matchmaking MVP featuring JWT-secured REST APIs, Spring Security authentication, MySQL relational architecture, Redis-backed recommendation caching, and RBAC using layered modular design.

---

## Tech Stack

| Layer           | Technology                          |
|-----------------|-------------------------------------|
| Language        | Java 17                             |
| Framework       | Spring Boot 3.2                     |
| Security        | Spring Security + JWT (stateless)   |
| Database        | MySQL 8                             |
| ORM             | JPA / Hibernate                     |
| Caching         | Redis                               |
| Build Tool      | Gradle                              |
| Code Gen        | Lombok                              |
| Validation      | Jakarta Bean Validation              |
| Architecture    | Layered (Controller → Service → Repository) |

---

## Features

### Authentication Module
- User registration with BCrypt password hashing
- JWT token-based stateless authentication
- Login with email/password
- Protected route access via Bearer token
- Role-Based Access Control (USER / ADMIN)

### User Profile Module
- Create, update, view, and delete profiles
- Fields: name, age, gender, profession, education, location, bio, interests

### Preference Module
- Set match preferences: age range, location, education, profession
- Upsert pattern (create or update seamlessly)

### Match Recommendation Engine
- Weighted compatibility algorithm scoring:
  - Age match (25 pts)
  - Location match (25 pts)
  - Education match (20 pts)
  - Profession match (15 pts)
  - Shared interests (15 pts)
- Results cached in Redis (`match_recommendations:{userId}`)
- Excludes self and previously interacted profiles
- Graceful degradation if Redis is unavailable

### Interaction Module
- Like / Pass on profiles
- View all liked profiles
- Cache invalidation on new interactions

### Admin Module
- View all users (ADMIN only)
- Ban / deactivate users
- Delete inappropriate profiles
- RBAC-protected endpoints via `@PreAuthorize`

---

## Architecture

```
com.matchmate
 ┣ config/          — Redis configuration
 ┣ security/        — JWT filter, util, SecurityConfig, UserDetailsService
 ┣ auth/            — AuthController, AuthService
 ┣ user/            — User entity, UserRepository, enums (Role, UserStatus)
 ┣ profile/         — Profile entity, repo, service, controller, Gender enum
 ┣ preference/      — Preference entity, repo, service, controller
 ┣ match/           — Interaction entity, repo, MatchService, MatchController
 ┣ admin/           — AdminController, AdminService
 ┣ exception/       — Global exception handler + custom exceptions
 ┗ dto/             — Request/Response DTOs + ApiResponse wrapper
```

---

## Database Design

```
┌──────────────┐     ┌──────────────┐     ┌──────────────┐
│    users     │     │   profiles   │     │ preferences  │
├──────────────┤     ├──────────────┤     ├──────────────┤
│ id (PK)      │◄──┐ │ id (PK)      │     │ id (PK)      │
│ email        │   └─│ user_id (FK) │     │ user_id (FK) │──►users
│ password     │     │ name         │     │ pref_age_min │
│ role         │     │ age          │     │ pref_age_max │
│ status       │     │ gender       │     │ pref_location│
│ created_at   │     │ profession   │     │ pref_education│
└──────────────┘     │ education    │     │ pref_profession│
                     │ location     │     └──────────────┘
                     │ bio          │
                     │ interests    │
                     └──────────────┘

┌──────────────────┐
│   interactions   │
├──────────────────┤
│ id (PK)          │
│ sender_id (FK)   │──► users
│ receiver_id (FK) │──► users
│ interaction_type │    (LIKE / PASS)
│ created_at       │
│ UNIQUE(sender_id,│
│   receiver_id)   │
└──────────────────┘
```

---

## API Endpoints

### Authentication
| Method | Endpoint         | Auth | Description              |
|--------|------------------|------|--------------------------|
| POST   | `/auth/register` | No   | Register new user        |
| POST   | `/auth/login`    | No   | Login and get JWT token  |
| GET    | `/auth/me`       | Yes  | Get current user info    |

### Profile
| Method | Endpoint           | Auth | Description              |
|--------|--------------------|------|--------------------------|
| POST   | `/profile`         | Yes  | Create profile           |
| PUT    | `/profile`         | Yes  | Update profile           |
| GET    | `/profile`         | Yes  | Get own profile          |
| GET    | `/profile/{userId}`| Yes  | View another profile     |
| DELETE | `/profile`         | Yes  | Delete own profile       |

### Preferences
| Method | Endpoint        | Auth | Description              |
|--------|-----------------|------|--------------------------|
| POST   | `/preferences`  | Yes  | Set/update preferences   |
| GET    | `/preferences`  | Yes  | Get own preferences      |

### Matches
| Method | Endpoint                   | Auth | Description              |
|--------|----------------------------|------|--------------------------|
| GET    | `/matches/recommendations` | Yes  | Get match recommendations|
| POST   | `/matches/like/{id}`       | Yes  | Like a profile           |
| POST   | `/matches/pass/{id}`       | Yes  | Pass on a profile        |
| GET    | `/matches/liked`           | Yes  | View liked profiles      |

### Admin (ADMIN role required)
| Method | Endpoint                     | Auth  | Description              |
|--------|------------------------------|-------|--------------------------|
| GET    | `/admin/users`               | ADMIN | View all users           |
| PUT    | `/admin/users/{id}/ban`      | ADMIN | Ban a user               |
| PUT    | `/admin/users/{id}/deactivate` | ADMIN | Deactivate a user      |
| DELETE | `/admin/users/{id}/profile`  | ADMIN | Delete user's profile    |

---

## Setup

### Prerequisites
- Java 17+
- MySQL 8+
- Redis 7+
- Gradle 8+

### Steps

1. **Clone the repository**
   ```bash
   git clone https://github.com/your-username/matchmate-backend.git
   cd matchmate-backend
   ```

2. **Create MySQL database**
   ```sql
   CREATE DATABASE matchmate_db;
   ```

3. **Configure application**

   Edit `src/main/resources/application.yml`:
   ```yaml
   spring:
     datasource:
       url: jdbc:mysql://localhost:3306/matchmate_db
       username: your_username
       password: your_password
   jwt:
     secret: your-256-bit-secret-key
   ```

4. **Start Redis**
   ```bash
   redis-server
   ```

5. **Run the application**
   ```bash
   ./gradlew bootRun
   ```

6. **Test with Postman**

   Import `docs/matchmate-api.postman_collection.json` into Postman.

---

## Redis Caching Strategy

- **Key pattern:** `match_recommendations:{userId}`
- **TTL:** 30 minutes (configurable)
- **Invalidation:** On new like/pass interaction
- **Graceful degradation:** Falls back to fresh computation if Redis is unavailable

---

## Security Design

- Stateless JWT authentication (no server-side session)
- BCrypt password hashing (cost factor 10)
- Role-based access: `USER` and `ADMIN`
- JWT filter extracts and validates token on every request
- Admin routes protected via `@PreAuthorize("hasRole('ADMIN')")`
- CORS configured for cross-origin requests

---

## Future Improvements

- [ ] Mutual match detection (both users liked each other)
- [ ] Messaging system for matched users
- [ ] Profile photo upload with S3
- [ ] Email verification on registration
- [ ] Pagination for recommendations and user lists
- [ ] Rate limiting on auth endpoints
- [ ] Swagger/OpenAPI documentation
- [ ] Docker Compose setup
- [ ] Unit and integration test coverage
- [ ] WebSocket notifications for new matches

---

## License

This project is built for educational and portfolio purposes.
