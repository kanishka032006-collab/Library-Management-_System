package com.example.library;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

final class LibraryRepository {
    static final double FINE_PER_DAY = 1.0;

    record Category(int id, String name) {
        @Override
        public String toString() {
            return name;
        }
    }

    record Book(int id, String isbn, String title, String author, int categoryId,
                String category, int totalCopies, int availableCopies) {
        @Override
        public String toString() {
            return title + " (" + availableCopies + " available)";
        }
    }

    record Loan(int id, String isbn, String title, String studentId, String studentName,
                LocalDate issueDate, LocalDate dueDate, LocalDate returnDate, double fine) {
    }

    List<Category> categories() throws SQLException {
        List<Category> values = new ArrayList<>();
        try (Connection connection = Database.connect();
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT id, name FROM categories ORDER BY name")) {
            while (result.next()) {
                values.add(new Category(result.getInt("id"), result.getString("name")));
            }
        }
        return values;
    }

    void addCategory(String name) throws SQLException {
        String cleaned = required(name, "Category name");
        try (Connection connection = Database.connect();
             var query = connection.prepareStatement("INSERT INTO categories(name) VALUES(?)")) {
            query.setString(1, cleaned);
            query.executeUpdate();
        }
    }

    void renameCategory(int id, String name) throws SQLException {
        String cleaned = required(name, "Category name");
        try (Connection connection = Database.connect();
             var query = connection.prepareStatement("UPDATE categories SET name = ? WHERE id = ?")) {
            query.setString(1, cleaned);
            query.setInt(2, id);
            query.executeUpdate();
        }
    }

    void deleteCategory(int id) throws SQLException {
        try (Connection connection = Database.connect();
             var query = connection.prepareStatement("DELETE FROM categories WHERE id = ?")) {
            query.setInt(1, id);
            if (query.executeUpdate() == 0) {
                throw new SQLException("Category no longer exists.");
            }
        }
    }

    List<Book> books(String search) throws SQLException {
        String term = "%" + (search == null ? "" : search.trim()) + "%";
        String sql = """
                SELECT b.id, b.isbn, b.title, b.author, b.category_id, c.name AS category,
                       b.total_copies,
                       b.total_copies - (SELECT COUNT(*) FROM loans l
                                         WHERE l.book_id = b.id AND l.return_date IS NULL) AS available
                FROM books b JOIN categories c ON c.id = b.category_id
                WHERE b.isbn LIKE ? OR b.title LIKE ? OR b.author LIKE ? OR c.name LIKE ?
                ORDER BY b.title
                """;
        List<Book> values = new ArrayList<>();
        try (Connection connection = Database.connect(); var query = connection.prepareStatement(sql)) {
            for (int i = 1; i <= 4; i++) {
                query.setString(i, term);
            }
            try (ResultSet result = query.executeQuery()) {
                while (result.next()) {
                    values.add(new Book(result.getInt("id"), result.getString("isbn"),
                            result.getString("title"), result.getString("author"),
                            result.getInt("category_id"), result.getString("category"),
                            result.getInt("total_copies"), result.getInt("available")));
                }
            }
        }
        return values;
    }

    void saveBook(Book book) throws SQLException {
        String isbn = required(book.isbn(), "ISBN");
        String title = required(book.title(), "Title");
        String author = required(book.author(), "Author");
        if (book.totalCopies() < 0) {
            throw new IllegalArgumentException("Total copies cannot be negative.");
        }
        try (Connection connection = Database.connect()) {
            if (book.id() == 0) {
                try (var query = connection.prepareStatement(
                        "INSERT INTO books(isbn, title, author, category_id, total_copies) VALUES(?, ?, ?, ?, ?)")) {
                    bindBook(query, book, isbn, title, author, 1);
                    query.executeUpdate();
                }
            } else {
                int activeLoans;
                try (var query = connection.prepareStatement(
                        "SELECT COUNT(*) FROM loans WHERE book_id = ? AND return_date IS NULL")) {
                    query.setInt(1, book.id());
                    try (ResultSet result = query.executeQuery()) {
                        result.next();
                        activeLoans = result.getInt(1);
                    }
                }
                if (book.totalCopies() < activeLoans) {
                    throw new IllegalArgumentException("Total copies cannot be less than copies currently on loan ("
                            + activeLoans + ").");
                }
                try (var query = connection.prepareStatement(
                        "UPDATE books SET isbn = ?, title = ?, author = ?, category_id = ?, total_copies = ? WHERE id = ?")) {
                    bindBook(query, book, isbn, title, author, 1);
                    query.setInt(6, book.id());
                    if (query.executeUpdate() == 0) {
                        throw new SQLException("Book no longer exists.");
                    }
                }
            }
        }
    }

    private static void bindBook(java.sql.PreparedStatement query, Book book, String isbn,
                                 String title, String author, int first) throws SQLException {
        query.setString(first, isbn);
        query.setString(first + 1, title);
        query.setString(first + 2, author);
        query.setInt(first + 3, book.categoryId());
        query.setInt(first + 4, book.totalCopies());
    }

    void deleteBook(int id) throws SQLException {
        try (Connection connection = Database.connect();
             var query = connection.prepareStatement("DELETE FROM books WHERE id = ?")) {
            query.setInt(1, id);
            if (query.executeUpdate() == 0) {
                throw new SQLException("Book no longer exists.");
            }
        }
    }

    void issueBook(int bookId, String studentId, String studentName, LocalDate issueDate,
                   LocalDate dueDate) throws SQLException {
        if (required(studentId, "Student ID").isEmpty()
                || required(studentName, "Student name").isEmpty()) {
            throw new IllegalArgumentException("Student ID and name are required.");
        }
        if (dueDate.isBefore(issueDate)) {
            throw new IllegalArgumentException("Due date cannot be before the issue date.");
        }
        try (Connection connection = Database.connect()) {
            connection.setAutoCommit(false);
            try {
                int available;
                try (var query = connection.prepareStatement("""
                        SELECT b.total_copies - COUNT(l.id) AS available
                        FROM books b LEFT JOIN loans l ON l.book_id = b.id AND l.return_date IS NULL
                        WHERE b.id = ? GROUP BY b.id
                        """)) {
                    query.setInt(1, bookId);
                    try (ResultSet result = query.executeQuery()) {
                        if (!result.next()) {
                            throw new SQLException("Book no longer exists.");
                        }
                        available = result.getInt("available");
                    }
                }
                if (available < 1) {
                    throw new IllegalArgumentException("No copies of this book are currently available.");
                }
                try (var query = connection.prepareStatement("""
                        INSERT INTO loans(book_id, student_id, student_name, issue_date, due_date)
                        VALUES(?, ?, ?, ?, ?)
                        """)) {
                    query.setInt(1, bookId);
                    query.setString(2, studentId.trim());
                    query.setString(3, studentName.trim());
                    query.setString(4, issueDate.toString());
                    query.setString(5, dueDate.toString());
                    query.executeUpdate();
                }
                connection.commit();
            } catch (Exception exception) {
                connection.rollback();
                throw exception;
            }
        }
    }

    List<Loan> activeLoans() throws SQLException {
        return loans("WHERE l.return_date IS NULL ORDER BY l.due_date, b.title");
    }

    List<Loan> history() throws SQLException {
        return loans("ORDER BY l.issue_date DESC, l.id DESC");
    }

    private List<Loan> loans(String suffix) throws SQLException {
        String sql = """
                SELECT l.id, b.isbn, b.title, l.student_id, l.student_name,
                       l.issue_date, l.due_date, l.return_date, l.fine
                FROM loans l JOIN books b ON b.id = l.book_id
                """ + suffix;
        List<Loan> values = new ArrayList<>();
        try (Connection connection = Database.connect();
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(sql)) {
            while (result.next()) {
                String returned = result.getString("return_date");
                values.add(new Loan(result.getInt("id"), result.getString("isbn"),
                        result.getString("title"), result.getString("student_id"),
                        result.getString("student_name"), LocalDate.parse(result.getString("issue_date")),
                        LocalDate.parse(result.getString("due_date")),
                        returned == null ? null : LocalDate.parse(returned), result.getDouble("fine")));
            }
        }
        return values;
    }

    double returnBook(int loanId, LocalDate returnDate) throws SQLException {
        try (Connection connection = Database.connect()) {
            connection.setAutoCommit(false);
            try {
                LocalDate dueDate;
                LocalDate issueDate;
                try (var query = connection.prepareStatement(
                        "SELECT issue_date, due_date FROM loans WHERE id = ? AND return_date IS NULL")) {
                    query.setInt(1, loanId);
                    try (ResultSet result = query.executeQuery()) {
                        if (!result.next()) {
                            throw new SQLException("This loan has already been returned or no longer exists.");
                        }
                        issueDate = LocalDate.parse(result.getString("issue_date"));
                        dueDate = LocalDate.parse(result.getString("due_date"));
                    }
                }
                if (returnDate.isBefore(issueDate) || returnDate.isAfter(LocalDate.now())) {
                    throw new IllegalArgumentException("Return date must be on or after the issue date and cannot be in the future.");
                }
                long lateDays = Math.max(0, ChronoUnit.DAYS.between(dueDate, returnDate));
                double fine = lateDays * FINE_PER_DAY;
                try (var query = connection.prepareStatement(
                        "UPDATE loans SET return_date = ?, fine = ? WHERE id = ? AND return_date IS NULL")) {
                    query.setString(1, returnDate.toString());
                    query.setDouble(2, fine);
                    query.setInt(3, loanId);
                    if (query.executeUpdate() != 1) {
                        throw new SQLException("Loan was updated by another operation. Refresh and try again.");
                    }
                }
                connection.commit();
                return fine;
            } catch (Exception exception) {
                connection.rollback();
                throw exception;
            }
        }
    }

    private static String required(String value, String label) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(label + " is required.");
        }
        return value.trim();
    }
}
