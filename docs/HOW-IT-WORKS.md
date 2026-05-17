# MatchMate — How Everything Works (Beginner Guide)

This document explains **every part** of the MatchMate backend in plain language.
If you're a Level 1 engineer reading this for the first time, read it top-to-bottom.
By the end you'll understand what every file does and how the pieces connect.

---

## Table of Contents

1. [The Big Picture](#1-the-big-picture)
2. [What Happens When You Hit "Run"](#2-what-happens-when-you-hit-run)
3. [The Request Journey (Lifecycle of an API Call)](#3-the-request-journey)
4. [Layered Architecture — Why We Split Code Into Layers](#4-layered-architecture)
5. [Project Structure Explained](#5-project-structure-explained)
6. [build.gradle — The Grocery List](#6-buildgradle--the-grocery-list)
7. [application.yml — The Settings File](#7-applicationyml--the-settings-file)
8. [Entities — Your Database Tables as Java Classes](#8-entities--your-database-tables-as-java-classes)
9. [Repositories — Talking to the Database](#9-repositories--talking-to-the-database)
10. [DTOs — What Goes In and What Comes Out](#10-dtos--what-goes-in-and-what-comes-out)
11. [Security — JWT Authentication Explained Step by Step](#11-security--jwt-authentication-explained)
12. [Services — Where Business Logic Lives](#12-services--where-business-logic-lives)
13. [Controllers — The Front Door](#13-controllers--the-front-door)
14. [Exception Handling — When Things Go Wrong](#14-exception-handling--when-things-go-wrong)
15. [Redis Caching — Making Things Faster](#15-redis-caching--making-things-faster)
16. [The Match Recommendation Algorithm](#16-the-match-recommendation-algorithm)
17. [Lombok — Less Boilerplate Code](#17-lombok--less-boilerplate-code)
18. [Complete Flow Examples](#18-complete-flow-examples)
19. [Common Annotations Cheat Sheet](#19-common-annotations-cheat-sheet)
20. [Glossary](#20-glossary)

---

## 1. The Big Picture

MatchMate is a **dating/matchmaking app backend**. Think of it like Tinder's server — no UI, just the brain.

**What it does:**
- Users sign up and log in (authentication)
- Users create a profile about themselves
- Users set preferences (what they're looking for)
- The system recommends compatible people
- Users can like or pass on profiles
- Admins can manage/ban users

**How clients talk to it:**
A frontend app (mobile/web) sends **HTTP requests** (like `POST /auth/login`) and gets back **JSON responses**. That's it. This backend is a REST API.

```
┌──────────┐    HTTP Request     ┌──────────────────┐      SQL       ┌─────────┐
│  Mobile  │ ─────────────────► │  MatchMate       │ ◄────────────► │  MySQL  │
│  App or  │ ◄───────────────── │  Spring Boot     │                └─────────┘
│  Postman │    JSON Response    │  Backend         │      Get/Set   ┌─────────┐
└──────────┘                     │                  │ ◄────────────► │  Redis  │
                                 └──────────────────┘                └─────────┘
```

---

## 2. What Happens When You Hit "Run"

When you run `./gradlew bootRun`, here's what happens in order:

```
1. Gradle reads build.gradle → downloads all libraries (Spring, JWT, etc.)
2. Java compiles all your .java files into .class bytecode
3. Spring Boot starts up:
   a. Reads application.yml (database URL, Redis config, JWT secret, etc.)
   b. Scans all packages under com.matchmate for annotations (@Service, @Controller, etc.)
   c. Creates "beans" — single instances of your classes that Spring manages
   d. Connects to MySQL and auto-creates/updates tables (because of ddl-auto: update)
   e. Connects to Redis
   f. Sets up the security filter chain (which URLs need auth, which don't)
   g. Starts an embedded Tomcat web server on port 8080
4. Server is ready → "Started MatchmateApplication in X seconds"
```

**Key takeaway:** Spring Boot does a LOT automatically. You write the classes, add annotations, and Spring wires everything together.

---

## 3. The Request Journey

Let's trace what happens when someone calls `POST /auth/login`:

```
Client sends:
POST http://localhost:8080/auth/login
Body: { "email": "john@example.com", "password": "secret123" }

         │
         ▼
┌─ STEP 1: Tomcat receives the HTTP request ──────────────────────┐
│  The embedded web server accepts the connection                  │
└──────────────────────────────────────────────────────────────────┘
         │
         ▼
┌─ STEP 2: Security Filter Chain ─────────────────────────────────┐
│  JwtAuthFilter checks: is there a "Bearer <token>" header?       │
│  For /auth/login → No token needed (it's in permitAll list)      │
│  Request passes through to the controller                        │
└──────────────────────────────────────────────────────────────────┘
         │
         ▼
┌─ STEP 3: Controller ────────────────────────────────────────────┐
│  AuthController.login() receives the request                     │
│  @Valid checks: is email valid? is password not blank?            │
│  If invalid → MethodArgumentNotValidException → 400 response     │
│  If valid → calls AuthService.login()                            │
└──────────────────────────────────────────────────────────────────┘
         │
         ▼
┌─ STEP 4: Service ───────────────────────────────────────────────┐
│  AuthService.login():                                            │
│  1. authenticationManager.authenticate() → checks password       │
│     (Spring Security hashes the input and compares with DB)      │
│  2. If wrong password → BadCredentialsException → 401            │
│  3. If correct → finds user from DB via UserRepository           │
│  4. Generates JWT token with email + role                        │
│  5. Returns AuthResponse(token, email, role)                     │
└──────────────────────────────────────────────────────────────────┘
         │
         ▼
┌─ STEP 5: Repository (called inside Service) ────────────────────┐
│  userRepository.findByEmail("john@example.com")                  │
│  → Hibernate generates: SELECT * FROM users WHERE email = ?      │
│  → MySQL returns the row → Hibernate maps it to User object      │
└──────────────────────────────────────────────────────────────────┘
         │
         ▼
┌─ STEP 6: Response ──────────────────────────────────────────────┐
│  Controller wraps result in ApiResponse and sends:               │
│  HTTP 200                                                        │
│  {                                                               │
│    "success": true,                                              │
│    "message": "Login successful",                                │
│    "data": {                                                     │
│      "token": "eyJhbGciOiJIUzI1NiIs...",                        │
│      "email": "john@example.com",                                │
│      "role": "USER"                                              │
│    }                                                             │
│  }                                                               │
└──────────────────────────────────────────────────────────────────┘
```

**For protected routes** (like `GET /profile`), the flow is the same except Step 2 is more important — the JWT filter extracts the token, validates it, and sets up "this is user X" in the SecurityContext before the request reaches the controller.

---

## 4. Layered Architecture

We split code into **layers**, each with one job:

```
┌─────────────────────────────────────────────────────────┐
│                    CLIENT (Postman/App)                   │
└────────────────────────┬────────────────────────────────┘
                         │ HTTP
                         ▼
┌─────────────────────────────────────────────────────────┐
│  CONTROLLER LAYER                                        │
│  "The receptionist"                                      │
│  • Receives HTTP requests                                │
│  • Validates input                                       │
│  • Calls the right service method                        │
│  • Returns HTTP responses                                │
│  • Does NOT contain business logic                       │
└────────────────────────┬────────────────────────────────┘
                         │ Java method call
                         ▼
┌─────────────────────────────────────────────────────────┐
│  SERVICE LAYER                                           │
│  "The brain"                                             │
│  • Contains all business logic                           │
│  • Decides what to do with data                          │
│  • Calls repositories to read/write database             │
│  • Calls Redis for caching                               │
│  • Throws exceptions when rules are broken               │
└────────────────────────┬────────────────────────────────┘
                         │ Java method call
                         ▼
┌─────────────────────────────────────────────────────────┐
│  REPOSITORY LAYER                                        │
│  "The filing cabinet"                                    │
│  • Talks to the database                                 │
│  • You define method names, Spring writes the SQL        │
│  • findByEmail() → SELECT * FROM users WHERE email = ?   │
│  • save() → INSERT or UPDATE                             │
└────────────────────────┬────────────────────────────────┘
                         │ SQL via Hibernate
                         ▼
┌─────────────────────────────────────────────────────────┐
│                      DATABASE (MySQL)                     │
└─────────────────────────────────────────────────────────┘
```

**Why?** If you want to change how passwords are hashed, you only change the Service. The Controller and Repository don't care. Each layer is **independent** and **replaceable**.

---

## 5. Project Structure Explained

```
src/main/java/com/matchmate/
│
├── MatchmateApplication.java      ← The starting point (main method)
│
├── config/
│   └── RedisConfig.java           ← Tells Spring how to connect to Redis
│
├── security/                      ← Everything about "who are you?" and "are you allowed?"
│   ├── SecurityConfig.java        ← Which URLs need login, which don't
│   ├── JwtUtil.java               ← Creates and reads JWT tokens
│   ├── JwtAuthFilter.java         ← Checks every request for a valid token
│   └── CustomUserDetailsService   ← Loads user from DB for Spring Security
│
├── auth/                          ← Registration and login
│   ├── AuthController.java
│   └── AuthService.java
│
├── user/                          ← User entity and database access
│   ├── User.java                  ← The @Entity → maps to "users" table
│   ├── UserRepository.java        ← Interface to query users table
│   ├── Role.java                  ← Enum: USER, ADMIN
│   └── UserStatus.java            ← Enum: ACTIVE, BANNED, DEACTIVATED
│
├── profile/                       ← User profiles (name, age, bio, etc.)
│   ├── Profile.java               ← Entity → "profiles" table
│   ├── ProfileRepository.java
│   ├── ProfileService.java
│   ├── ProfileController.java
│   └── Gender.java                ← Enum: MALE, FEMALE, OTHER
│
├── preference/                    ← What the user is looking for
│   ├── Preference.java            ← Entity → "preferences" table
│   ├── PreferenceRepository.java
│   ├── PreferenceService.java
│   └── PreferenceController.java
│
├── match/                         ← Recommendations + like/pass
│   ├── Interaction.java           ← Entity → "interactions" table
│   ├── InteractionType.java       ← Enum: LIKE, PASS
│   ├── InteractionRepository.java
│   ├── MatchService.java          ← The recommendation algorithm + Redis caching
│   └── MatchController.java
│
├── admin/                         ← Admin-only operations
│   ├── AdminService.java
│   └── AdminController.java
│
├── dto/                           ← Data Transfer Objects (what goes over the wire)
│   ├── ApiResponse.java           ← Standard wrapper: { success, message, data }
│   ├── request/                   ← What the client SENDS to us
│   │   ├── RegisterRequest.java
│   │   ├── LoginRequest.java
│   │   ├── ProfileRequest.java
│   │   └── PreferenceRequest.java
│   └── response/                  ← What we SEND BACK to the client
│       ├── AuthResponse.java
│       ├── UserInfoResponse.java
│       ├── ProfileResponse.java
│       ├── PreferenceResponse.java
│       ├── MatchRecommendationResponse.java
│       └── AdminUserResponse.java
│
└── exception/                     ← Error handling
    ├── GlobalExceptionHandler.java    ← Catches ALL exceptions in one place
    ├── ResourceNotFoundException.java ← "thing not found" → 404
    ├── BadRequestException.java       ← "bad input" → 400
    └── DuplicateResourceException.java← "already exists" → 409
```

---

## 6. build.gradle — The Grocery List

Think of `build.gradle` as your shopping list. It tells Gradle "download these libraries for me":

```groovy
dependencies {
    // Spring Boot Web — gives us @RestController, HTTP handling, embedded Tomcat
    implementation 'org.springframework.boot:spring-boot-starter-web'

    // Spring Data JPA — talk to databases using Java objects instead of raw SQL
    implementation 'org.springframework.boot:spring-boot-starter-data-jpa'

    // Spring Security — authentication, authorization, password hashing
    implementation 'org.springframework.boot:spring-boot-starter-security'

    // Validation — @NotBlank, @Email, @Min, @Max annotations for input checking
    implementation 'org.springframework.boot:spring-boot-starter-validation'

    // Redis — in-memory cache for fast data access
    implementation 'org.springframework.boot:spring-boot-starter-data-redis'

    // JJWT — library to create and verify JWT tokens
    implementation 'io.jsonwebtoken:jjwt-api:0.12.5'
    runtimeOnly 'io.jsonwebtoken:jjwt-impl:0.12.5'
    runtimeOnly 'io.jsonwebtoken:jjwt-jackson:0.12.5'

    // MySQL driver — Java needs this to talk the MySQL protocol
    runtimeOnly 'com.mysql:mysql-connector-j'

    // Lombok — auto-generates getters, setters, constructors, builders
    compileOnly 'org.projectlombok:lombok'
    annotationProcessor 'org.projectlombok:lombok'
}
```

**Why `implementation` vs `runtimeOnly` vs `compileOnly`?**
- `implementation` = needed when writing code AND when running
- `runtimeOnly` = only needed when running (you never `import` it directly)
- `compileOnly` = only needed when compiling (Lombok generates code at compile time, then it's done)

---

## 7. application.yml — The Settings File

This is where you configure everything **without changing code**:

```yaml
server:
  port: 8080                    # App runs on http://localhost:8080

spring:
  datasource:
    url: jdbc:mysql://localhost:3306/matchmate_db  # MySQL connection URL
    username: root                                  # DB username
    password:                                       # DB password (fill in yours)

  jpa:
    hibernate:
      ddl-auto: update          # AUTO-CREATE tables from your @Entity classes
                                # "update" = create new tables/columns, never delete
    show-sql: true              # Print SQL queries in the console (for debugging)

  data:
    redis:
      host: localhost           # Redis server address
      port: 6379                # Default Redis port

jwt:
  secret: matchmate-super-...   # Secret key to sign JWT tokens (keep this private!)
  expiration: 86400000          # Token expires after 24 hours (in milliseconds)

app:
  recommendations:
    cache-ttl: 1800             # Cache recommendations for 30 minutes (in seconds)
    max-results: 10             # Return top 10 matches
```

**What does `ddl-auto: update` mean?**
Hibernate looks at your `@Entity` classes, compares them to the actual MySQL tables, and:
- Creates tables that don't exist
- Adds columns that are missing
- Never drops/deletes anything

This is great for development. In production, you'd use `validate` or `none` and manage schema changes manually.

---

## 8. Entities — Your Database Tables as Java Classes

An **entity** is a Java class that maps to a database table. Each instance = one row.

### User.java → "users" table

```java
@Entity                           // "This class is a database table"
@Table(name = "users")            // Table is called "users"
@Getter @Setter                   // Lombok: auto-generate getters & setters
@NoArgsConstructor                // Lombok: generate User() constructor
@AllArgsConstructor               // Lombok: generate User(id, email, password, ...) constructor
@Builder                          // Lombok: generate User.builder().email("...").build() pattern
public class User {

    @Id                           // This field is the PRIMARY KEY
    @GeneratedValue(strategy = GenerationType.IDENTITY)  // Auto-increment (MySQL handles it)
    private Long id;

    @Column(unique = true, nullable = false)  // email must be unique, can't be null
    private String email;

    @Column(nullable = false)
    private String password;       // Stored as BCrypt hash, NEVER plain text

    @Enumerated(EnumType.STRING)   // Store as "USER" or "ADMIN" string, not 0/1
    @Builder.Default               // When using builder, default to USER
    private Role role = Role.USER;

    @Enumerated(EnumType.STRING)
    @Builder.Default
    private UserStatus status = UserStatus.ACTIVE;

    @Column(name = "created_at", updatable = false)  // Can't change after creation
    private LocalDateTime createdAt;

    // One user has one profile. "mappedBy" means Profile owns the relationship.
    @OneToOne(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
    private Profile profile;

    // One user has one preference set
    @OneToOne(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
    private Preference preference;

    @PrePersist   // Called automatically BEFORE saving to DB for the first time
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
```

**How this becomes a MySQL table:**
```sql
CREATE TABLE users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    email VARCHAR(255) UNIQUE NOT NULL,
    password VARCHAR(255) NOT NULL,
    role ENUM('USER', 'ADMIN') NOT NULL,
    status ENUM('ACTIVE', 'BANNED', 'DEACTIVATED') NOT NULL,
    created_at DATETIME
);
```

### Relationships Explained:

```
users (1) ──────── (1) profiles       One user has one profile
users (1) ──────── (1) preferences    One user has one preference set
users (1) ──────── (N) interactions   One user can like/pass many others
```

- `@OneToOne` = one user → one profile
- `@ManyToOne` = many interactions → one user (the sender)
- `cascade = CascadeType.ALL` = if you delete a User, delete their Profile too
- `orphanRemoval = true` = if you set `user.setProfile(null)`, delete the old Profile
- `fetch = FetchType.LAZY` = don't load the Profile from DB until you actually access it (performance optimization)

---

## 9. Repositories — Talking to the Database

A repository is an **interface** (not a class!) that extends `JpaRepository`. Spring auto-generates the implementation.

```java
public interface UserRepository extends JpaRepository<User, Long> {
    //                                                ^^^^  ^^^^
    //                                           Entity type  Primary key type

    Optional<User> findByEmail(String email);
    //       ^^^^  ^^^^^^^^^^^
    //   Return type  Method name → Spring reads this and generates:
    //                SELECT * FROM users WHERE email = ?

    boolean existsByEmail(String email);
    // → SELECT COUNT(*) > 0 FROM users WHERE email = ?
}
```

**You write ZERO SQL.** Spring Data JPA reads the method name and generates the query.

Method name patterns:
| Method Name | Generated SQL |
|---|---|
| `findByEmail(email)` | `WHERE email = ?` |
| `findByUserId(userId)` | `WHERE user_id = ?` |
| `findBySenderIdAndReceiverId(s, r)` | `WHERE sender_id = ? AND receiver_id = ?` |
| `findBySenderIdAndInteractionType(s, t)` | `WHERE sender_id = ? AND interaction_type = ?` |
| `deleteByUserId(userId)` | `DELETE FROM profiles WHERE user_id = ?` |
| `existsByEmail(email)` | `SELECT COUNT(*) > 0 FROM users WHERE email = ?` |

**JpaRepository also gives you free methods:**
- `save(entity)` → INSERT or UPDATE
- `findById(id)` → SELECT by primary key
- `findAll()` → SELECT * (get everything)
- `deleteById(id)` → DELETE by primary key

---

## 10. DTOs — What Goes In and What Comes Out

**DTO = Data Transfer Object.** It's a simple class that carries data between layers.

### Why not just use Entity classes directly?

```
❌ BAD: Send User entity directly to client
   → Exposes password hash, internal IDs, lazy-loaded relationships
   → Client can send fields you don't want them to set (like "role": "ADMIN")

✅ GOOD: Use DTOs
   → Request DTO: only fields the client is ALLOWED to send
   → Response DTO: only fields the client SHOULD see
```

### Request DTO (what the client sends):

```java
@Data           // Lombok: getters + setters + toString + equals + hashCode
public class RegisterRequest {

    @NotBlank(message = "Email is required")    // Can't be null or empty
    @Email(message = "Invalid email format")    // Must be valid email format
    private String email;

    @NotBlank(message = "Password is required")
    @Size(min = 6, message = "Password must be at least 6 characters")
    private String password;
}
```

When the client sends `{ "email": "", "password": "ab" }`, the `@Valid` annotation on the controller triggers validation, and the client gets:
```json
{
  "success": false,
  "message": "Validation failed",
  "data": {
    "email": "Email is required",
    "password": "Password must be at least 6 characters"
  }
}
```

### Response DTO (what we send back):

```java
@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class AuthResponse {
    private String token;    // JWT token
    private String email;    // User's email
    private String role;     // "USER" or "ADMIN"
    // Notice: NO password field. We never send passwords back.
}
```

### ApiResponse Wrapper:

Every single API response is wrapped in this:

```java
public class ApiResponse<T> {
    private boolean success;   // true or false
    private String message;    // Human-readable message
    private T data;            // The actual payload (can be any type)
}
```

So every response looks like:
```json
{
  "success": true,
  "message": "Login successful",
  "data": { ... actual data ... }
}
```

This makes it **consistent** — the frontend always knows the shape of the response.

---

## 11. Security — JWT Authentication Explained

This is the most complex part. Let's break it down.

### What is JWT?

JWT (JSON Web Token) is like a **digital ID card** the server gives you after login.

```
┌─────────────────────────────────────────────────────────────┐
│                         JWT Token                            │
│                                                              │
│  eyJhbGciOiJIUzI1NiJ9.                          ← Header   │
│  eyJzdWIiOiJqb2huQGV4YW1wbGUuY29tIiwicm9sZSI... ← Payload  │
│  .SflKxwRJSMeKKF2QT4fwpMeJf36POk6yJV_adQssw5c   ← Signature│
└─────────────────────────────────────────────────────────────┘
```

It has 3 parts separated by dots:
1. **Header:** Algorithm used (HS256)
2. **Payload:** Data inside (email, role, expiration time)
3. **Signature:** Proof that the server created it (using the secret key)

**Why JWT?** The server doesn't need to remember logged-in users (no sessions). The token itself contains all the info. This is "stateless authentication."

### The 4 Security Files:

#### File 1: JwtUtil.java — "The token factory"

```
What it does:
├── generateToken(email, role)  → Creates a new JWT token
├── extractEmail(token)         → Reads the email from a token
├── extractRole(token)          → Reads the role from a token
├── isTokenValid(token)         → Checks if token is real and not expired
└── extractClaims(token)        → Internal: decodes the token payload
```

How `generateToken` works:
```java
Jwts.builder()
    .subject(email)                              // Put email in the token
    .claims(Map.of("role", role))                // Put role in the token
    .issuedAt(new Date())                        // When it was created
    .expiration(new Date(now + 86400000))         // Expires in 24 hours
    .signWith(key)                               // Sign with secret key
    .compact();                                   // Build the string
```

How validation works:
```java
Jwts.parser()
    .verifyWith(key)        // Use same secret key to verify
    .build()
    .parseSignedClaims(token)  // If signature doesn't match → exception
    .getPayload();             // If expired → exception
// If we get here, token is valid
```

#### File 2: JwtAuthFilter.java — "The bouncer"

This runs on **every single HTTP request** before it reaches any controller.

```
Every request comes in
         │
         ▼
Does it have an "Authorization: Bearer <token>" header?
         │
    ┌────┴────┐
    │ NO      │ YES
    │         │
    ▼         ▼
Let it      Extract the token (remove "Bearer " prefix)
through*         │
                 ▼
            Is the token valid? (not expired, signature matches)
                 │
            ┌────┴────┐
            │ NO      │ YES
            │         │
            ▼         ▼
         Let it    Extract email from token
         through*  Load user from database
            │      Set "this request is from user X" in SecurityContext
            │         │
            ▼         ▼
         Continue to controller...

* "Let it through" without setting auth → Spring Security will block it
  if the URL requires authentication
```

#### File 3: CustomUserDetailsService.java — "The lookup helper"

Spring Security needs a way to load a user from the database. This class does that:

```java
public UserDetails loadUserByUsername(String email) {
    // 1. Find user in MySQL by email
    User user = userRepository.findByEmail(email).orElseThrow(...);

    // 2. Convert our User entity to Spring Security's UserDetails format
    return new org.springframework.security.core.userdetails.User(
        user.getEmail(),           // username
        user.getPassword(),        // hashed password (for login verification)
        List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))
        //                                  ^^^^^^
        //                      Spring Security requires "ROLE_" prefix
        //                      So Role.ADMIN becomes "ROLE_ADMIN"
    );
}
```

#### File 4: SecurityConfig.java — "The rule book"

This tells Spring Security THE RULES:

```java
http
    .csrf(disable)               // Disable CSRF (not needed for stateless APIs)
    .cors(enable)                // Allow cross-origin requests
    .sessionManagement(STATELESS) // Don't create HTTP sessions (we use JWT)
    .authorizeHttpRequests(auth -> auth
        .requestMatchers("/auth/register", "/auth/login").permitAll()
        //  ↑ Anyone can access register and login (no token needed)

        .requestMatchers("/admin/**").hasRole("ADMIN")
        //  ↑ Only users with ROLE_ADMIN can access /admin/*

        .anyRequest().authenticated()
        //  ↑ Everything else requires a valid JWT token
    )
    .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);
    //  ↑ Run our JWT filter BEFORE Spring's default auth filter
```

### The complete auth flow:

```
REGISTRATION:
1. Client sends email + password to POST /auth/register
2. Server checks if email already exists
3. Server hashes password with BCrypt:
   "secret123" → "$2a$10$xQ5E9m3J..." (irreversible one-way hash)
4. Saves user to database (with hashed password)
5. Generates JWT token
6. Returns token to client

LOGIN:
1. Client sends email + password to POST /auth/login
2. AuthenticationManager:
   a. Loads user from DB (via CustomUserDetailsService)
   b. Hashes the input password with BCrypt
   c. Compares with stored hash
   d. If they match → success. If not → BadCredentialsException
3. Generates JWT token
4. Returns token to client

USING PROTECTED ROUTES:
1. Client sends request with header: Authorization: Bearer eyJhbG...
2. JwtAuthFilter intercepts → validates token → sets SecurityContext
3. Controller can now call SecurityContextHolder to know WHO is making the request
```

### How password hashing works (BCrypt):

```
Input: "secret123"
                │
                ▼
         BCrypt.encode()
                │
                ▼
Output: "$2a$10$xQ5E9m3JkL7Abc123..."
        ^^^^
        This is the "cost factor" — how many times to hash
        Higher = slower = more secure against brute force

IMPORTANT: BCrypt is ONE-WAY.
You can NOT reverse "$2a$10$xQ5..." back to "secret123".
To verify a login, BCrypt hashes the input again and compares the hashes.
```

---

## 12. Services — Where Business Logic Lives

Services contain the **rules and decisions**. Let's look at key examples:

### AuthService.register():

```java
public AuthResponse register(RegisterRequest request) {
    // RULE: No duplicate emails
    if (userRepository.existsByEmail(request.getEmail())) {
        throw new DuplicateResourceException("Email already registered");
    }

    // Build a User entity
    User user = User.builder()
            .email(request.getEmail())
            .password(passwordEncoder.encode(request.getPassword()))
            //        ^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^
            //        CRITICAL: Never store plain passwords!
            .build();
            // role defaults to USER, status defaults to ACTIVE (via @Builder.Default)

    userRepository.save(user);    // INSERT INTO users ...

    String token = jwtUtil.generateToken(user.getEmail(), user.getRole().name());

    return AuthResponse.builder()
            .token(token)
            .email(user.getEmail())
            .role(user.getRole().name())
            .build();
}
```

### ProfileService — how "get current user" works:

Many services need to know **who is making the request**. Here's the pattern:

```java
private User getCurrentUser() {
    // Spring Security stored the user's email in the SecurityContext
    // (this was done by JwtAuthFilter)
    String email = SecurityContextHolder.getContext().getAuthentication().getName();

    // Look up the full User entity from DB
    return userRepository.findByEmail(email)
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));
}
```

So when a user calls `POST /profile`, the flow is:
1. JWT filter reads the token → knows email is "john@example.com"
2. Sets it in SecurityContext
3. ProfileService calls `getCurrentUser()` → gets the full User object
4. Creates the profile linked to that user

### @Transactional explained:

```java
@Transactional
public ProfileResponse updateProfile(ProfileRequest request) {
    // Everything inside this method runs in a DATABASE TRANSACTION
    // If anything throws an exception, ALL changes are ROLLED BACK
    // Either everything succeeds, or nothing changes
}
```

---

## 13. Controllers — The Front Door

Controllers are thin — they just receive requests and call services:

```java
@RestController                        // "I handle HTTP requests and return JSON"
@RequestMapping("/profile")            // All my endpoints start with /profile
@RequiredArgsConstructor               // Lombok: inject dependencies via constructor
public class ProfileController {

    private final ProfileService profileService;  // Injected by Spring

    @PostMapping                       // POST /profile
    public ResponseEntity<ApiResponse<ProfileResponse>> createProfile(
            @Valid @RequestBody ProfileRequest request) {
    //  ^^^^^^ ^^^^^^^^^^^^
    //  Validate  Parse JSON body into ProfileRequest object

        ProfileResponse response = profileService.createProfile(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)    // HTTP 201
                .body(ApiResponse.success("Profile created", response));
    }

    @GetMapping("/{userId}")           // GET /profile/5
    public ResponseEntity<ApiResponse<ProfileResponse>> getProfile(
            @PathVariable Long userId) {
    //  ^^^^^^^^^^^^^
    //  {userId} from URL → Long userId parameter

        ProfileResponse response = profileService.getProfileByUserId(userId);
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}
```

### HTTP Methods mapping:
| Annotation | HTTP Method | Used For |
|---|---|---|
| `@GetMapping` | GET | Read/fetch data |
| `@PostMapping` | POST | Create something new |
| `@PutMapping` | PUT | Update something existing |
| `@DeleteMapping` | DELETE | Remove something |

### HTTP Status Codes we use:
| Code | Meaning | When |
|---|---|---|
| 200 OK | Success | Successful read/update/delete |
| 201 Created | Created successfully | Successful registration/profile creation |
| 400 Bad Request | Invalid input | Validation errors |
| 401 Unauthorized | Not logged in | Missing/invalid JWT token |
| 403 Forbidden | Not allowed | User trying to access admin routes |
| 404 Not Found | Doesn't exist | Profile/User not found |
| 409 Conflict | Duplicate | Email already registered |
| 500 Internal Server Error | Bug | Unexpected server error |

---

## 14. Exception Handling — When Things Go Wrong

Instead of handling errors in every controller, we have ONE central handler:

```java
@RestControllerAdvice  // "I catch exceptions from ALL controllers"
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    //                 ^^^^^^^^^^^^^^^^^^^^^^^^
    //                 When this exception is thrown ANYWHERE...
    public ResponseEntity<ApiResponse<Void>> handleNotFound(ResourceNotFoundException ex) {
        return ResponseEntity
                .status(HttpStatus.NOT_FOUND)     // ...return 404
                .body(ApiResponse.error(ex.getMessage()));
    }
    // Similar handlers for BadRequest(400), Duplicate(409), etc.
}
```

**How it flows:**

```
ProfileService: throw new ResourceNotFoundException("Profile not found")
        │
        ▼  (exception bubbles up through Controller)
        │
GlobalExceptionHandler catches it → returns:
HTTP 404
{
  "success": false,
  "message": "Profile not found",
  "data": null
}
```

**Without this**, uncaught exceptions would return ugly 500 errors with stack traces (which could leak internal details — a security risk!).

---

## 15. Redis Caching — Making Things Faster

### What is Redis?

Redis is an **in-memory database** — it stores data in RAM instead of disk. This makes it extremely fast (microseconds vs milliseconds).

We use it to **cache recommendation results** so we don't recalculate them every time.

### How it works in MatchMate:

```
User requests GET /matches/recommendations
        │
        ▼
Check Redis: does key "match_recommendations:42" exist?
        │
   ┌────┴────┐
   │ YES     │ NO (cache miss)
   │         │
   ▼         ▼
Return     Run the recommendation algorithm (expensive!)
cached     Score all candidates, sort, pick top 10
result           │
(fast!)          ▼
           Save result to Redis with key "match_recommendations:42"
           Set TTL (Time To Live) = 30 minutes
                 │
                 ▼
           Return fresh result
```

### Cache invalidation:

When a user likes or passes on someone, their recommendations change. So we **delete their cache**:

```java
// After a like/pass interaction:
redisTemplate.delete("match_recommendations:" + userId);
// Next time they ask for recommendations → cache miss → fresh calculation
```

### RedisConfig.java:

```java
@Bean
public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory factory) {
    RedisTemplate<String, Object> template = new RedisTemplate<>();
    template.setConnectionFactory(factory);
    template.setKeySerializer(new StringRedisSerializer());
    //       ↑ Keys are stored as plain strings: "match_recommendations:42"
    template.setValueSerializer(new GenericJackson2JsonRedisSerializer());
    //       ↑ Values are stored as JSON (so we can cache Java objects)
    return template;
}
```

### Graceful degradation:

Notice the try-catch around Redis calls:
```java
try {
    Object cached = redisTemplate.opsForValue().get(cacheKey);
} catch (Exception e) {
    log.warn("Redis read failed...");
    // If Redis is down, we don't crash — we just compute fresh results
}
```

This means: **if Redis goes down, the app still works** (just slower).

---

## 16. The Match Recommendation Algorithm

This is a **weighted scoring system** that gives each candidate a score out of 100:

```
┌─────────────────────────────────────────────────┐
│          COMPATIBILITY SCORE (max 100)           │
├─────────────────────┬───────────────────────────┤
│  Age Match          │  25 points                │
│  Location Match     │  25 points                │
│  Education Match    │  20 points                │
│  Profession Match   │  15 points                │
│  Shared Interests   │  15 points                │
└─────────────────────┴───────────────────────────┘
```

### Step-by-step:

```
1. Get the current user's profile and preferences
2. Get ALL other profiles from the database
3. Filter out:
   ├── Yourself (can't match with yourself)
   ├── People you already liked/passed
   └── Banned/deactivated users
4. For each remaining candidate, calculate score:
   │
   ├── AGE (25 pts):
   │   Does candidate's age fall within your preferred range?
   │   Yes → +25  |  No preference set → +12.5
   │
   ├── LOCATION (25 pts):
   │   Does candidate's location match your preferred location?
   │   Yes → +25  |  Same as YOUR location (no pref set) → +15
   │
   ├── EDUCATION (20 pts):
   │   Does candidate's education match your preference?
   │   Yes → +20
   │
   ├── PROFESSION (15 pts):
   │   Does candidate's profession match your preference?
   │   Yes → +15
   │
   └── INTERESTS (15 pts):
       Your interests: "hiking, coding, music"
       Their interests: "hiking, music, cooking"
       Overlap: 2 out of 3 = 66.7%
       Score: 0.667 × 15 = +10 points

5. Sort all candidates by score (highest first)
6. Return top 10
7. Cache the result in Redis for 30 minutes
```

### Example:

```
You: Age 28, New York, Masters, Engineer, interests: hiking,coding,music
Preferences: Age 25-32, New York, Masters, Engineer

Candidate A: Age 27, New York, Masters, Engineer, hiking,coding,travel
  Age: 27 is in [25-32] → +25
  Location: New York = New York → +25
  Education: Masters = Masters → +20
  Profession: Engineer = Engineer → +15
  Interests: 2/3 shared → +10
  TOTAL: 95/100 ⭐

Candidate B: Age 35, Chicago, Bachelors, Designer, cooking,art
  Age: 35 NOT in [25-32] → +0
  Location: Chicago ≠ New York → +0
  Education: Bachelors ≠ Masters → +0
  Profession: Designer ≠ Engineer → +0
  Interests: 0/3 shared → +0
  TOTAL: 0/100

Result: [Candidate A (95), ..., Candidate B (0)]
```

---

## 17. Lombok — Less Boilerplate Code

Lombok is a code generator. It reads annotations and generates boring code at compile time.

### What you write vs what Java actually gets:

```java
// What you write (with Lombok):
@Getter @Setter
private String name;

// What Java actually compiles (Lombok generates this):
private String name;
public String getName() { return this.name; }
public void setName(String name) { this.name = name; }
```

### Common Lombok annotations:

| Annotation | What it generates |
|---|---|
| `@Getter` | `getName()` for each field |
| `@Setter` | `setName(x)` for each field |
| `@Data` | `@Getter` + `@Setter` + `toString()` + `equals()` + `hashCode()` |
| `@NoArgsConstructor` | `new User()` (empty constructor) |
| `@AllArgsConstructor` | `new User(id, email, password, ...)` (all fields) |
| `@Builder` | `User.builder().email("...").password("...").build()` |
| `@RequiredArgsConstructor` | Constructor with `final` fields (used for dependency injection) |
| `@Slf4j` | Creates a `log` variable for logging |
| `@Builder.Default` | Default value when using the builder pattern |

### @RequiredArgsConstructor for Dependency Injection:

```java
@Service
@RequiredArgsConstructor      // Lombok generates the constructor below
public class AuthService {
    private final UserRepository userRepository;        // ← final
    private final PasswordEncoder passwordEncoder;      // ← final
    private final JwtUtil jwtUtil;                      // ← final
    private final AuthenticationManager authManager;    // ← final

    // Lombok generates:
    // public AuthService(UserRepository userRepository,
    //                    PasswordEncoder passwordEncoder,
    //                    JwtUtil jwtUtil,
    //                    AuthenticationManager authManager) {
    //     this.userRepository = userRepository;
    //     this.passwordEncoder = passwordEncoder;
    //     this.jwtUtil = jwtUtil;
    //     this.authManager = authManager;
    // }

    // Spring sees this constructor and automatically passes in
    // the right beans (objects it manages)
}
```

---

## 18. Complete Flow Examples

### Example 1: User signs up and creates a profile

```
STEP 1: Register
────────────────
POST /auth/register
{ "email": "alice@example.com", "password": "mypass123" }

→ AuthController.register()
  → AuthService.register()
    → Check: does alice@example.com exist? No.
    → Hash password: "mypass123" → "$2a$10$abc..."
    → Save to DB: INSERT INTO users (email, password, role, status) ...
    → Generate JWT token
  ← Return: { token: "eyJ...", email: "alice@example.com", role: "USER" }


STEP 2: Create Profile (with token from Step 1)
────────────────────────────────────────────────
POST /profile
Headers: Authorization: Bearer eyJ...
{
  "name": "Alice",
  "age": 26,
  "gender": "FEMALE",
  "profession": "Designer",
  "education": "Bachelors",
  "location": "San Francisco",
  "bio": "Love art and coffee",
  "interests": "art,coffee,hiking,photography"
}

→ JwtAuthFilter: token valid → user is alice@example.com
→ ProfileController.createProfile()
  → ProfileService.createProfile()
    → getCurrentUser() → find Alice's User entity from DB
    → Check: does Alice already have a profile? No.
    → Build Profile entity and save
  ← Return: { id: 1, userId: 1, name: "Alice", age: 26, ... }


STEP 3: Set Preferences
───────────────────────
POST /preferences
Headers: Authorization: Bearer eyJ...
{ "preferredAgeMin": 25, "preferredAgeMax": 35, "preferredLocation": "San Francisco" }

→ PreferenceService.setPreference()
  → Existing preference? No → create new one
  → Save to DB
  ← Return preference data


STEP 4: Get Recommendations
───────────────────────────
GET /matches/recommendations
Headers: Authorization: Bearer eyJ...

→ MatchService.getRecommendations()
  → Check Redis cache for "match_recommendations:1" → miss
  → Load Alice's profile and preferences
  → Load ALL other active profiles
  → Filter out already-interacted users
  → Score each candidate (0-100)
  → Sort by score, take top 10
  → Cache result in Redis (TTL 30 min)
  ← Return: [{ userId: 5, name: "Bob", score: 87.5 }, ...]


STEP 5: Like someone
─────────────────────
POST /matches/like/5
Headers: Authorization: Bearer eyJ...

→ MatchService.likeProfile(5)
  → Check: is receiverId == myId? No, good.
  → Does user 5 exist? Yes.
  → Already interacted with user 5? No → create new Interaction(LIKE)
  → Delete Redis cache "match_recommendations:1" (invalidate)
  ← Return: "Profile liked"
```

### Example 2: Admin bans a user

```
POST /auth/login
{ "email": "admin@matchmate.com", "password": "adminpass" }
← Token returned (this user has role ADMIN)

GET /admin/users
Headers: Authorization: Bearer eyJ...(admin token)

→ SecurityConfig: /admin/** requires ROLE_ADMIN ← token has ADMIN role ✓
→ AdminController.getAllUsers()
  → AdminService.getAllUsers()
    → userRepository.findAll()
  ← Return: [{ id: 1, email: "alice@...", status: "ACTIVE" }, ...]

PUT /admin/users/1/ban
Headers: Authorization: Bearer eyJ...(admin token)

→ AdminService.banUser(1)
  → Find user 1, set status = BANNED
  → Save
  ← "User banned"
```

---

## 19. Common Annotations Cheat Sheet

### Spring Boot
| Annotation | Meaning |
|---|---|
| `@SpringBootApplication` | "This is the main class, start everything" |
| `@Configuration` | "This class defines beans (Spring-managed objects)" |
| `@Bean` | "Create this object and let Spring manage it" |
| `@Value("${jwt.secret}")` | "Read this value from application.yml" |

### Spring Web
| Annotation | Meaning |
|---|---|
| `@RestController` | "I handle HTTP requests and return JSON" |
| `@RequestMapping("/path")` | "My base URL path" |
| `@GetMapping` / `@PostMapping` etc. | HTTP method handlers |
| `@RequestBody` | "Parse the JSON body into this object" |
| `@PathVariable` | "Get the value from the URL path" |
| `@Valid` | "Validate this object before using it" |

### Spring Data / JPA
| Annotation | Meaning |
|---|---|
| `@Entity` | "This class maps to a database table" |
| `@Table(name = "x")` | "The table is named x" |
| `@Id` | "This is the primary key" |
| `@GeneratedValue` | "Database auto-generates this value" |
| `@Column` | "Customize column properties" |
| `@OneToOne` / `@ManyToOne` | "Relationship between tables" |
| `@Enumerated(EnumType.STRING)` | "Store enum as string, not number" |
| `@PrePersist` | "Run this before first save" |
| `@Transactional` | "Run in a database transaction" |

### Spring Security
| Annotation | Meaning |
|---|---|
| `@EnableWebSecurity` | "Enable security features" |
| `@EnableMethodSecurity` | "Allow @PreAuthorize on methods" |
| `@PreAuthorize("hasRole('ADMIN')")` | "Only admins can call this" |

### Dependency Injection
| Annotation | Meaning |
|---|---|
| `@Service` | "I'm a service bean" (business logic) |
| `@Component` | "I'm a generic bean" (Spring creates and manages me) |
| `@RequiredArgsConstructor` | "Generate constructor for final fields" (= inject dependencies) |

---

## 20. Glossary

| Term | Plain English |
|---|---|
| **Bean** | An object that Spring creates and manages for you |
| **Dependency Injection** | Instead of creating objects with `new`, Spring passes them to you |
| **JWT** | A signed token that proves who you are (like a digital ID card) |
| **BCrypt** | A one-way password hashing algorithm |
| **Stateless** | Server doesn't remember you between requests (token carries all info) |
| **RBAC** | Role-Based Access Control — different roles can do different things |
| **DTO** | Data Transfer Object — a plain class to move data between layers |
| **Entity** | A Java class that maps to a database table |
| **Repository** | Interface for database operations (Spring writes the SQL) |
| **ORM** | Object-Relational Mapping — converting between Java objects and DB rows |
| **Hibernate** | The ORM library that implements JPA |
| **JPA** | Java Persistence API — the standard interface for ORMs |
| **Filter** | Code that runs before/after every HTTP request |
| **SecurityContext** | Spring's way of remembering "who is the current user" for this request |
| **Cache** | Storing computed results so you don't recompute them |
| **TTL** | Time To Live — how long cached data stays valid |
| **CORS** | Cross-Origin Resource Sharing — letting a frontend on a different domain call your API |
| **CSRF** | Cross-Site Request Forgery — an attack we disable because we use JWT |
| **REST API** | An API that uses HTTP methods (GET/POST/PUT/DELETE) with JSON |
| **Gradle** | Build tool that downloads libraries and compiles your code |
| **Lombok** | Library that generates boilerplate code (getters/setters/constructors) |

---

## Quick Reference: What to tell an interviewer

> "MatchMate is a matchmaking platform backend I built with Spring Boot. It has **JWT-based stateless authentication** with BCrypt password hashing, **role-based access control** for user and admin roles, a **layered architecture** with controllers, services, and repositories, **MySQL** for relational data storage with JPA/Hibernate, and **Redis caching** for the recommendation engine. The match algorithm uses a weighted scoring system across 5 factors. I used the **DTO pattern** to separate API contracts from internal entities, and **centralized exception handling** with `@RestControllerAdvice`."

---

*This guide covers the MatchMate codebase at `/Users/sankar-17308/Personal/TF/matchmate-backend`.*
