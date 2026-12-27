# Full-Stack Library App — React + Spring Boot

A full-stack online library. Readers browse and search books, check them out, renew and return loans, write reviews, ask the librarians questions, and pay late fees with Stripe. Admins add, restock and remove books, and answer readers' questions.

- **Backend:** Spring Boot REST API secured with Auth0 JWTs, MySQL storage, Stripe payments, served over HTTPS
- **Frontend:** React + TypeScript single-page app with Auth0 login and Stripe Elements

---

## Tech stack

| Layer    | Technology |
|----------|------------|
| Backend  | Java 25, Spring Boot 3.5.16, Spring Web, Spring Data JPA, Spring Data REST, Spring Security (OAuth2 resource server via `okta-spring-boot-starter` 3.0.6), Stripe Java 34, Lombok, Maven Wrapper |
| Database | MySQL 8+ (tested with 9.0) |
| Frontend | React 18, TypeScript 4.9, Create React App 5, React Router 5, `@auth0/auth0-react`, `@stripe/react-stripe-js` |
| Auth     | Auth0 (OIDC): login in the SPA, JWT validation in the API, an `admin` role for librarians |
| Payments | Stripe (test mode) |

## Repository structure

```
.
├── 01-starter-files/                 # SQL scripts, images and CSS used to bootstrap the project
│   ├── Scripts/                      # Database schema + sample data
│   └── Images/                       # Book covers and public images
├── 02-backend/spring-boot-library/   # Spring Boot REST API
│   └── src/main/java/com/luv2code/springbootlibrary/
│       ├── config/                   # Security, Spring Data REST and Clock config
│       ├── controller/               # REST controllers (books, reviews, messages, admin, payment)
│       ├── dao/                      # Spring Data JPA repositories
│       ├── entity/                   # JPA entities
│       ├── requestmodels/ responsemodels/
│       ├── service/                  # Business logic
│       └── utils/                    # JWT claim extraction
├── 03-frontend/react-library/        # React + TypeScript SPA
│   └── src/
│       ├── layouts/                  # Pages (Home, Search, Checkout, Shelf, Messages, Admin, Payment)
│       ├── models/                   # TypeScript models
│       └── lib/auth0Config.ts        # Auth0 client configuration
└── Section 10. Home Page Static Files/  # Reference home page components
```

## Prerequisites

- **JDK 25**, needed by the build (`java.version=25` in `pom.xml`). Maven comes with the `./mvnw` wrapper.
- **Node.js 18+** and npm
- **MySQL 8+** running on `localhost:3306`
- A free **Auth0** account and a free **Stripe** account. Step-by-step setup is below. No real money and no business verification are needed.
- A locally trusted SSL certificate for the React dev server, for example made with [mkcert](https://github.com/FiloSottile/mkcert)

> **Why do I need my own accounts?** Secrets are never committed to this repository (see [Security notes](#security-notes)). Auth0 and Stripe test mode are free, and setting them up takes about 15 minutes.

## Getting started

### 1. Auth0 setup (authentication)

The app needs Auth0 to issue tokens with these claims:

| Token | Claim | Read by | Used for |
|-------|-------|---------|----------|
| Access token | `email` | backend (`ExtractJWT`) | identifying the user in every `/secure/` request |
| Access token | `userType` = `admin` | backend (`AdminController`, `MessagesController`) | allowing admin endpoints |
| ID token | `https://reactlibraryapp.com/roles` (array) | frontend (`Navbar`, `ManageLibraryPage`) | showing the *Admin* page |

**1.1 Create a tenant.** Sign up at [auth0.com](https://auth0.com) (the free plan is enough). Your tenant domain looks like `dev-abc123.eu.auth0.com`.

**1.2 Create the API** (this is the backend):
1. Go to **Applications → APIs → Create API**.
2. Enter:
   - **Name:** `React Library API`
   - **Identifier:** `http://localhost:8080` (this is the *audience*; it's only an ID, not a URL that gets called)
   - **Signing algorithm:** `RS256`
3. In the API's **Settings**, turn on **Allow Offline Access** and save. The SPA uses refresh tokens, so this is required.

**1.3 Create the SPA application** (this is the frontend):
1. Go to **Applications → Applications → Create Application** and choose **Single Page Web Applications**.
2. In **Settings**, set:

   | Field | Value |
   |-------|-------|
   | Allowed Callback URLs | `https://localhost:3000/callback` |
   | Allowed Logout URLs | `https://localhost:3000` |
   | Allowed Web Origins | `https://localhost:3000` |
   | Allowed Origins (CORS) | `https://localhost:3000` |

3. Check that **Refresh Token Rotation** is enabled (it's on by default for SPAs), then save.
4. Note the **Domain** and **Client ID**.

**1.4 Create the users.** The app has two kinds of users. Create one of each, so you can try every feature:

| User | Example email | Auth0 role | What they can do |
|------|---------------|------------|------------------|
| **Test user** (reader) | `reader@example.com` | none | Search books, check out up to 5, renew, return, write reviews, ask questions, pay late fees |
| **Admin user** (librarian) | `admin@example.com` | `admin` | Everything a reader can do, **plus** the *Admin* page: add books, change stock, delete books, answer readers' questions |

1. Create the role: **User Management → Roles → Create Role**, name it `admin` (lowercase, since the code checks for exactly `admin`).
2. Create the two users: **User Management → Users → Create User**, connection **Username-Password-Authentication**, with an email and password for each. You can also sign up through the app's login page instead.
3. Make the admin: open the admin user, then **Roles → Assign Roles → admin**. Leave the test user without roles, which makes it a regular reader.

A role change takes effect at the next login, so log out and back in after assigning it.

**1.5 Add the claims with an Action:**
1. Go to **Actions → Library → Create Action → Build from scratch**.
2. Name it `Add library claims` and choose the trigger **Login / Post Login**.
3. Replace the code with:
   ```js
   exports.onExecutePostLogin = async (event, api) => {
     const roles = event.authorization?.roles ?? [];

     // Frontend (Navbar, ManageLibraryPage) reads the roles from the ID token
     api.idToken.setCustomClaim('https://reactlibraryapp.com/roles', roles);

     // Backend (ExtractJWT) reads these claims from the access token
     api.accessToken.setCustomClaim('email', event.user.email);
     if (roles.includes('admin')) {
       api.accessToken.setCustomClaim('userType', 'admin');
     }
   };
   ```
4. Click **Deploy**.
5. Go to **Actions → Triggers → post-login**, drag `Add library claims` into the flow, and click **Apply**. If you skip this, the Action never runs.

**1.6 Put the values in the project:**

| Where | Setting | Value |
|-------|---------|-------|
| `03-frontend/react-library/src/lib/auth0Config.ts` | `clientId` | SPA **Client ID** (step 1.3) |
| | `issuer` | tenant domain **without** `https://`, for example `dev-abc123.eu.auth0.com` |
| | `audience` | `http://localhost:8080` |
| `02-backend/spring-boot-library/.env` | `AUTH0_ISSUER` | `https://dev-abc123.eu.auth0.com/` (**with** `https://` and the trailing `/`, because it must match the token's `iss` exactly) |
| | `AUTH0_AUDIENCE` | `http://localhost:8080` |
| | `AUTH0_CLIENT_ID`, `AUTH0_CLIENT_SECRET` | Client ID and secret of the Machine-to-Machine application linked to the API. Auth0 usually creates one called *React Library API (Test Application)*; if it didn't, create a *Machine to Machine* application and authorize it for the API. |

**Check the tokens.** Once the app runs, log in, open the browser dev tools → **Network**, and pick any request to `/api/.../secure/...`. Copy the token from its `Authorization: Bearer …` header and paste it into [jwt.io](https://jwt.io):

- **Test user:** the token has `email` and no `userType`.
- **Admin user:** the token has `email` and `userType: "admin"`.

If the claims are missing, the Action isn't attached to the post-login trigger (step 1.5).

### 2. Stripe setup (payments)

**2.1 Create an account** at [stripe.com](https://stripe.com). You don't need to activate payments or add business details, because the app only uses **test mode** (a sandbox). Make sure the dashboard is in test mode: the keys start with `pk_test_` and `sk_test_`.

**2.2 Copy the API keys** from **Developers → API keys**:

| Key | Looks like | Where it goes |
|-----|-----------|---------------|
| Publishable key | `pk_test_…` | `03-frontend/react-library/src/index.tsx`, in `loadStripe('pk_test_…')`. This key is public, so it's fine in frontend code. |
| Secret key | `sk_test_…` | `02-backend/spring-boot-library/.env`, as `STRIPE_SECRET_KEY`. Never commit it. |

Nothing else needs configuring. The backend creates PaymentIntents with automatic payment methods, and cards are enabled by default.

**2.3 Try a payment.** A late fee is **$1 per overdue day**, added when an overdue book is returned. To get a fee without waiting 7 days:
1. Log in as the **test user** and check out any book.
2. Move its due date into the past:
   ```sql
   UPDATE reactlibrarydatabase.checkout
   SET return_date = '2026-01-01'
   WHERE user_email = 'reader@example.com';
   ```
3. Return the book on the **Shelf** page. The fee appears on the **Fees** page.
4. Pay with test card **`4242 4242 4242 4242`**, any future expiry date, any CVC and any ZIP code. The payment shows up in the Stripe dashboard under **Payments**.

### 3. Database

Run the SQL scripts from `01-starter-files/Scripts` in this order. The first one creates the `reactlibrarydatabase` schema:

```bash
cd 01-starter-files/Scripts
mysql -u root -p < React-Springboot-Add-Tables-Script-1.sql
mysql -u root -p reactlibrarydatabase < React-SpringBoot-Add-Books-Script-2.sql
mysql -u root -p reactlibrarydatabase < React-SpringBoot-Add-Books-Script-3.sql
mysql -u root -p reactlibrarydatabase < React-SpringBoot-Add-Books-Script-4.sql
mysql -u root -p reactlibrarydatabase < React-SpringBoot-Add-Books-Script-5.sql
mysql -u root -p reactlibrarydatabase < "Payment Script/Payment Script.sql"
```

Tables: `book`, `review`, `checkout`, `history`, `messages`, `payment`.

### 4. Backend (Spring Boot)

1. `application.properties` has no secrets. Every sensitive value is read from an environment variable. You can export the variables, or put them in a git-ignored `.env` file in the backend folder, which Spring loads automatically (`spring.config.import=optional:file:.env[.properties]`):
   ```bash
   cd 02-backend/spring-boot-library
   cp .env.example .env   # then fill in the values
   ```

   | Variable | Required | Default |
   |----------|----------|---------|
   | `DB_URL` | no | `jdbc:mysql://localhost:3306/reactlibrarydatabase` |
   | `DB_USERNAME` | no | `root` |
   | `DB_PASSWORD` | **yes** | |
   | `AUTH0_ISSUER` | **yes** | for example `https://<your-tenant>.auth0.com/` (see step 1.6) |
   | `AUTH0_AUDIENCE` | no | `http://localhost:8080` |
   | `AUTH0_CLIENT_ID` | **yes** | |
   | `AUTH0_CLIENT_SECRET` | **yes** | |
   | `STRIPE_SECRET_KEY` | **yes** | `sk_test_…` (see step 2.2) |
   | `SSL_KEY_STORE_PASSWORD` | **yes** | password of `luv2code-keystore.p12` |

   The JDBC URL needs no extra parameters: TLS, UTF-8 and authentication work with the driver defaults. The only setting that matters, `connectionTimeZone=UTC` (dates are stored in UTC), is in `application.properties`, so it applies whatever `DB_URL` you use.

2. Run the API:
   ```bash
   ./mvnw spring-boot:run
   ```

The API serves on **https://localhost:8443/api**, with a self-signed certificate from the `luv2code-keystore.p12` keystore. Open that URL once in your browser and accept the certificate, or the frontend's requests will fail.

### 5. Frontend (React)

1. Create your env file:
   ```bash
   cd 03-frontend/react-library
   cp .env.example .env
   ```
   then fill it in:
   ```dotenv
   SSL_CRT_FILE=ssl-localhost/localhost.crt
   SSL_KEY_FILE=ssl-localhost/localhost.key
   REACT_APP_API='https://localhost:8443/api'
   ```
   `ssl-localhost/` and `.env` are git-ignored.
2. Make sure `src/lib/auth0Config.ts` holds your Auth0 SPA values (step 1.6) and `src/index.tsx` your Stripe publishable key (step 2.2).
3. Install and start:
   ```bash
   npm install
   npm start
   ```

The app opens at **https://localhost:3000**.

## Features

| Area | What it does |
|------|--------------|
| Home | Carousel of top books, library services, links to the shelf |
| Search | Search books by title, filter by category, paginated results |
| Book checkout | Book details, star rating, latest reviews, check out (up to 5 loans), leave a review |
| Shelf | Current loans with due dates: return or renew; loan history |
| Messages | Ask the library a question and see admin responses |
| Fees | Pay outstanding late fees by card through Stripe |
| Admin (users with the `admin` role) | Add new books, increase/decrease/delete stock, answer open questions |

### Users and roles

| | Test user (reader) | Admin user (librarian) |
|---|:---:|:---:|
| Browse and search books, read reviews (no login needed) | ✅ | ✅ |
| Check out, renew and return books (*Shelf*) | ✅ | ✅ |
| Write reviews | ✅ | ✅ |
| Ask the library questions (*Messages*) | ✅ | ✅ |
| Pay late fees (*Fees*) | ✅ | ✅ |
| *Admin* page: add books, change stock, delete books | ❌ | ✅ |
| Answer readers' questions | ❌ | ✅ |

The admin check runs twice: the frontend reads the role from the ID token to show the *Admin* link and page, and the backend checks `userType` in the access token on every admin endpoint. A reader who calls an admin endpoint directly gets `403 Forbidden`.

**Try both users together.** In one browser window, log in as the test user and ask a question on *Messages*. In a private window, log in as the admin, open *Admin → Messages* and answer it. Back as the test user, the answer appears on *Messages*.

### Frontend routes

| Route | Access |
|-------|--------|
| `/home`, `/search`, `/checkout/:bookId`, `/reviewlist/:bookId`, `/login` | Public |
| `/shelf`, `/messages`, `/fees` | Login required (any user) |
| `/admin` | Login required, **admin user only** |

## API overview

Base URL: `https://localhost:8443/api`. Endpoints under `/secure/` require an `Authorization: Bearer <access token>` header.

### Custom endpoints

| Method | Endpoint | Description |
|--------|----------|-------------|
| GET  | `/books/secure/currentloans` | The current user's loans with days left |
| GET  | `/books/secure/currentloans/count` | Number of active loans |
| GET  | `/books/secure/ischeckedout/byuser?bookId=` | Whether the user has the book checked out |
| PUT  | `/books/secure/checkout?bookId=` | Check out a book |
| PUT  | `/books/secure/return?bookId=` | Return a book |
| PUT  | `/books/secure/renew/loan?bookId=` | Renew a loan |
| GET  | `/reviews/secure/user/book?bookId=` | Whether the user has reviewed the book |
| POST | `/reviews/secure` | Post a review |
| POST | `/messages/secure/add/message` | Ask a question |
| PUT  | `/messages/secure/admin/message` | *(admin)* Answer a question |
| POST | `/admin/secure/add/book` | *(admin)* Add a book |
| PUT  | `/admin/secure/increase/book/quantity?bookId=` | *(admin)* Increase stock |
| PUT  | `/admin/secure/decrease/book/quantity?bookId=` | *(admin)* Decrease stock |
| DELETE | `/admin/secure/delete/book?bookId=` | *(admin)* Delete a book |
| POST | `/payment/secure/payment-intent` | Create a Stripe PaymentIntent for the user's outstanding fees |
| PUT  | `/payment/secure/payment-complete?paymentIntentId=` | Verify the payment with Stripe and deduct it from the fees |

### Spring Data REST (read-only for books, reviews, messages)

| Endpoint | Description |
|----------|-------------|
| `/books`, `/books/{id}` | Paginated book list / single book |
| `/books/search/findByTitleContaining?title=` | Search by title |
| `/books/search/findByCategory?category=` | Filter by category |
| `/reviews/search/findByBookId?bookId=` | Reviews of a book |
| `/messages/search/findByUserEmail?userEmail=` | A user's questions |
| `/messages/search/findByClosed?closed=false` | Open questions (admin) |
| `/histories/search/findBooksByUserEmail?userEmail=` | A user's loan history |
| `/payments/search/findByUserEmail?userEmail=` | A user's outstanding fees |

CORS is allowed only from `https://localhost:3000`.

## Running tests

```bash
cd 02-backend/spring-boot-library
./mvnw test        # needs the variables above (env or .env)
```

```bash
cd 03-frontend/react-library
npm test
```

## Security notes

- Secrets (database password, Auth0 client secret, Stripe secret key, keystore password) are never stored in `application.properties`. They come from environment variables or a local `.env` file, which is git-ignored. Only `.env.example` with placeholders is committed.
- Values that ship to the browser are public by design: the Auth0 SPA client ID in `src/lib/auth0Config.ts` and the Stripe **publishable** key in `src/index.tsx`.
- Credentials that were committed in earlier versions of this repository are still in git history. Rotate them (new Auth0 client secret, new DB password, new keystore).
- For production, replace the self-signed keystore with a real certificate.

## Credits

Built while following the [luv2code](https://www.luv2code.com/) course *Full Stack: React and Java Spring Boot – The Developer Guide*.
