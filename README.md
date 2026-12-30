# 🚀 Resume Fit Analyzer

![React](https://img.shields.io/badge/React-19-blue?logo=react)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3.5-brightgreen?logo=springboot)
![Java](https://img.shields.io/badge/Java-21-orange?logo=openjdk)
![SQLite](https://img.shields.io/badge/SQLite-Database-blue?logo=sqlite)
![Vite](https://img.shields.io/badge/Vite-Frontend-purple?logo=vite)
![Git](https://img.shields.io/badge/Git-Version%20Control-red?logo=git)
![License](https://img.shields.io/badge/License-Educational-purple)

---

## 📖 About

Resume Fit Analyzer is a full-stack web application that analyzes resumes against job descriptions to evaluate ATS compatibility, identify missing skills, detect education and certifications, recommend top matching career paths, and provide actionable suggestions for improving resume quality.

This project was developed to strengthen skills in Full Stack Development, REST API development, and software engineering.

---

## 🌐 Demo

> Coming Soon

The application will be deployed after completing the production version.

---

# ✨ Features

- 📄 Upload Resume (PDF, text-based only — max 5 MB, max 50 pages; scanned/image-only PDFs without an embedded text layer are not supported, no OCR)
- 🎯 ATS Score Calculation (Option B: `matched required job skills / total required job skills × 100`)
- 🏢 Company Selection & 💼 Role Selection (18 roles)
- 🎯 Top Career Role Matching
- 📊 Interactive Dashboard & Analytics
- 📈 Deterministic Skill Detection & Alias Normalization (76 canonical skills, 72 aliases)
- 🔍 Optional Sanitized Skill Evidence Summaries (opt-in, transient, never persisted)
- 📋 Job Requirement Intelligence (experience, education, and certification matching)
- 🎓 Education & 📜 Certification Detection
- 💼 Project Detection
- 📑 Resume Health Report & 💡 Resume Improvement Suggestions
- 📊 ATS Score Breakdown
- 📄 Download PDF Report
- 🕒 Resume Analysis History, Side-by-Side Comparison & CSV Export
- 🔔 Notification Management (pagination, read state, direct analysis links, delete/clear)
- 🔐 JWT Authentication with HttpOnly Refresh Cookies & Profile/Account Management
- 🧩 Optional Browser-Side AI Foundation (disabled by default; zero paid AI APIs)

---

# 🛠 Tech Stack

## Frontend
• React.js (v19)
• Vite
• JavaScript (ES6+)
• HTML5
• CSS3

## Backend
• Java 21
• Spring Boot 3.3.5
• Spring Security (JWT access tokens + HttpOnly refresh cookies)
• Spring Data JPA / Hibernate
• Apache PDFBox 3.x (in-memory PDF text extraction; no OCR)
• Jackson (JSON processing)
• BCrypt (Password hashing)

## Analysis & Matching Engine
• Deterministic Skill-Overlap Scoring (Option B)
• Deterministic Skill Evidence Validation & Requirement Intelligence (no paid AI APIs or server-side ML models)

## Database
• SQLite

## Development Tools
• VS Code
• Maven Wrapper
• Git
• GitHub

---

# 🏗 System Architecture

```text
              Resume (PDF)
                     │
                     ▼
           React Frontend (Vite)
                     │
             REST API Requests (Port 8081)
                     │
                     ▼
          Spring Boot Java Backend
                     │
        Resume Text Extraction (PDFBox)
                     │
      ATS Analysis + Role Matching Engine
                     │
      SQLite Database Storage (JPA / Hibernate)
                     │
                     ▼
          Analytics Dashboard
```

---

# 📂 Project Structure

```text
Resume-Fit-Analyzer
│
├── backend
│   └── resume_analyzer.db
│
├── backend-java
│   ├── src/main/java/com/resumeanalyzer/
│   │   ├── catalog/
│   │   ├── config/
│   │   ├── controller/
│   │   ├── dto/
│   │   ├── entity/
│   │   ├── exception/
│   │   ├── repository/
│   │   └── service/
│   ├── src/main/resources/
│   │   └── application.properties
│   ├── src/test/java/com/resumeanalyzer/
│   ├── pom.xml
│   ├── mvnw
│   └── mvnw.cmd
│
├── frontend
│   ├── public/
│   ├── src/
│   │   ├── components/
│   │   ├── context/
│   │   ├── hooks/
│   │   ├── pages/
│   │   ├── styles/
│   │   └── utils/
│   ├── package.json
│   └── vite.config.js
│
└── README.md
```

---

# 📷 Screenshots

## Home Page

<img width="1920" height="1080" alt="image" src="https://github.com/user-attachments/assets/c211431c-1602-4b26-a361-c4df7d54caa3" />

## Dashboard

<img width="1920" height="1080" alt="image" src="https://github.com/user-attachments/assets/55d02fbe-6027-471b-a401-57d420825ed8" />

<img width="1920" height="1080" alt="image" src="https://github.com/user-attachments/assets/ed5710c6-9dee-46b8-bee7-eafb99b507c7" />

<img width="1920" height="1080" alt="image" src="https://github.com/user-attachments/assets/c871f142-96c4-41d2-99f4-a21cf34e1bee" />

## Analytics

<img width="1920" height="1080" alt="image" src="https://github.com/user-attachments/assets/b42aaa76-df6f-41ad-819e-1ce067bc4763" />

<img width="1920" height="1080" alt="image" src="https://github.com/user-attachments/assets/4e59a9ac-0db4-4738-a099-06bb4d7b285b" />

<img width="1920" height="1080" alt="image" src="https://github.com/user-attachments/assets/8c5e18a7-1c50-4f15-8e92-385b22031934" />


---

# ⚙ Installation

## Clone Repository

```bash
git clone https://github.com/maheshnaik-1/Resume-Fit-Analyzer.git
```

### Backend (Java / Spring Boot)

```bash
cd backend-java

# Run with Maven Wrapper (starts on http://localhost:8081)
.\mvnw.cmd spring-boot:run
# or on Linux/macOS:
# ./mvnw spring-boot:run
```

### Frontend (React / Vite)

```bash
cd frontend

npm install

npm run dev
```

---

## 🚧 Current Status

This project is under active development.

### Currently Implemented

✔ Resume Upload & Validation (text-based PDFs up to 5 MB / 50 pages; no OCR)

✔ ATS Score Calculation (Option B)

✔ Deterministic Skill Extraction, Evidence Validation & Alias Normalization

✔ JD Requirement Intelligence (experience, education & certifications)

✔ Role Matching (18 roles)

✔ JWT Authentication (HttpOnly refresh cookies) & User Profile Management

✔ Analytics Dashboard, History Comparison & CSV Export

✔ Notification Management & Saved-Analysis Navigation

✔ Optional Browser-Side AI Foundation (disabled by default)

### Planned

• Resume Builder

• Docker & Cloud Deployment

• Recruiter Dashboard

---

# 🎯 Future Roadmap

- ✅ Resume Upload & PDF Validation
- ✅ ATS Score (Option B)
- ✅ Deterministic Skill & Requirement Matching
- ✅ Role Matching
- ✅ Analytics Dashboard
- ✅ JWT Authentication & Profile Management
- ✅ Resume Analysis Comparison

### Upcoming Features

- 🤖 Optional Browser-Side AI Enhancements
- ✍ Cover Letter Generator
- 📄 Resume Builder
- 🐳 Docker Support
- ☁ Cloud Deployment
- 👨‍💼 Recruiter Dashboard

---

# 🤝 Contributing

Contributions, feature requests, and suggestions are welcome.

Feel free to fork the repository and submit a Pull Request.

---

## 📄 License

This project is open for educational and portfolio purposes.

Please contact the author before using substantial portions of the code in commercial projects.

---

# 👨‍💻 Author

**Mahesh Naik**

B.Tech Computer Science Engineering Student

GitHub:
https://github.com/maheshnaik-1
