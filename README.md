# Library Management System

A Java Swing desktop application backed by SQLite and JDBC.

## Requirements

- Java 17 or newer
- Maven 3.8 or newer

## Run

```powershell
mvn clean package
mvn exec:java -Dexec.mainClass=com.example.library.LibraryApp
```

The SQLite database is created at `data/library.db` in the current working
directory. The first launch initializes an administrator account:

- Username: `admin`
- Password: `admin123`

Change these credentials in a production deployment before allowing access.

## Features

- Administrator sign-in with salted PBKDF2 password hashes
- Search, add, edit and delete books
- Create, rename and delete book categories
- Issue books to students, record returns, and track copies in stock
- Calculate a fine of $1.00 per day after the due date
- Browse issue and return history, including assessed fines
