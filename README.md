# Book Worm E-Bookstore (Capstone Project)

A full-stack e-bookstore web application built with **Spring Boot 4.2**, **PostgreSQL 17**, and **React (Vite)** following an API-first OpenAPI 3.1 design.

## Tech Stack
- **Backend:** Java 17, Spring Boot 4.2.0, Spring Security (JWT), Spring Data JPA, SpringDoc OpenAPI / Swagger UI
- **Database:** PostgreSQL 17 (`bookworm_db` on port `5433`)
- **Frontend:** React, Vite, React Router, Axios
- **Testing:** JUnit 5, Mockito, Spring MockMvc

## Project File Structure

```text
book-worm-capstone/
├── backend/                          # Spring Boot REST API application
│   ├── src/main/java/com/bookworm/
│   │   ├── config/                   # Application & security property bindings
│   │   ├── controller/               # REST controllers (Auth, Books, Cart, Wishlist, Orders, Users)
│   │   ├── dto/                      # Request and response Data Transfer Objects
│   │   ├── entity/                   # JPA entities mapped to PostgreSQL tables
│   │   ├── repository/               # Spring Data JPA repositories
│   │   ├── security/                 # JWT token service, filters, and SecurityConfig (CORS & RBAC)
│   │   └── service/                  # Core business logic layer
│   ├── src/main/resources/
│   │   └── application.properties    # Server port (8081), datasource, JPA, and JWT settings
│   ├── src/test/java/com/bookworm/   # Automated JUnit 5 & Mockito unit/controller/integration tests
│   └── pom.xml                       # Maven dependencies and build configuration
├── frontend/                         # React + Vite storefront UI
│   ├── src/
│   │   ├── api/                      # Axios HTTP client with JWT request interceptor
│   │   ├── components/               # Reusable UI components (Navbar, BookCard, etc.)
│   │   ├── context/                  # Auth, Cart, and Wishlist state management
│   │   └── pages/                    # Home/Catalog, Book Details, Cart, Wishlist, Checkout, Orders, Auth
│   ├── index.html                    # Entry HTML template
│   └── package.json                  # Frontend dependencies and Vite scripts
├── .env.example                      # Template for required environment variables
├── .gitignore                        # Excludes build artifacts, node_modules, and local .env secrets
└── README.md                         # Project documentation and setup instructions