package com.example.library;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

final class MainFrame extends JFrame {
    private final LibraryRepository repository = new LibraryRepository();
    private final DefaultTableModel booksModel = model("ID", "ISBN", "Title", "Author", "Category", "Total", "Available");
    private final DefaultTableModel categoriesModel = model("ID", "Category");
    private final DefaultTableModel activeModel = model("Loan ID", "ISBN", "Book", "Student ID", "Student",
            "Issued", "Due", "Late days");
    private final DefaultTableModel historyModel = model("Loan ID", "ISBN", "Book", "Student ID", "Student",
            "Issued", "Due", "Returned", "Fine");
    private final JTable booksTable = new JTable(booksModel);
    private final JTable categoriesTable = new JTable(categoriesModel);
    private final JTable activeTable = new JTable(activeModel);
    private final JTable historyTable = new JTable(historyModel);
    private final JTextField search = new JTextField(22);

    MainFrame() {
        super("Library Management System");
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(900, 560));
        setSize(1100, 680);
        setLocationRelativeTo(null);

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Books", booksPanel());
        tabs.addTab("Categories", categoriesPanel());
        tabs.addTab("Issue / Return", loansPanel());
        tabs.addTab("History", historyPanel());
        JMenu account = new JMenu("Account");
        JMenuItem changePassword = new JMenuItem("Change password");
        changePassword.addActionListener(event -> changePassword());
        account.add(changePassword);
        JMenuBar menuBar = new JMenuBar();
        menuBar.add(account);
        setJMenuBar(menuBar);
        setContentPane(tabs);
        refreshAll();
    }

    private void changePassword() {
        JPasswordField current = new JPasswordField(18);
        JPasswordField next = new JPasswordField(18);
        JPasswordField confirm = new JPasswordField(18);
        JPanel fields = new JPanel(new GridLayout(0, 2, 8, 8));
        fields.add(new JLabel("Current password"));
        fields.add(current);
        fields.add(new JLabel("New password (8+ characters)"));
        fields.add(next);
        fields.add(new JLabel("Confirm new password"));
        fields.add(confirm);
        if (JOptionPane.showConfirmDialog(this, fields, "Change administrator password",
                JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        char[] currentPassword = current.getPassword();
        char[] newPassword = next.getPassword();
        char[] confirmation = confirm.getPassword();
        try {
            if (!java.util.Arrays.equals(newPassword, confirmation)) {
                throw new IllegalArgumentException("New password and confirmation do not match.");
            }
            Database.changePassword("admin", currentPassword, newPassword);
            showMessage("Administrator password changed.");
        } catch (Exception exception) {
            showError(exception);
        } finally {
            java.util.Arrays.fill(currentPassword, '\0');
            java.util.Arrays.fill(newPassword, '\0');
            java.util.Arrays.fill(confirmation, '\0');
        }
    }

    private JPanel booksPanel() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton find = new JButton("Search");
        JButton clear = new JButton("Clear");
        JButton add = new JButton("Add book");
        JButton edit = new JButton("Edit selected");
        JButton delete = new JButton("Delete selected");
        actions.add(new JLabel("Search title, author, ISBN or category:"));
        actions.add(search);
        actions.add(find);
        actions.add(clear);
        actions.add(add);
        actions.add(edit);
        actions.add(delete);
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        panel.add(actions, BorderLayout.NORTH);
        panel.add(new JScrollPane(booksTable), BorderLayout.CENTER);
        find.addActionListener(event -> refreshBooks());
        search.addActionListener(event -> refreshBooks());
        clear.addActionListener(event -> {
            search.setText("");
            refreshBooks();
        });
        add.addActionListener(event -> editBook(null));
        edit.addActionListener(event -> {
            LibraryRepository.Book book = selectedBook();
            if (book != null) editBook(book);
        });
        delete.addActionListener(event -> deleteBook());
        return panel;
    }

    private JPanel categoriesPanel() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton add = new JButton("Add category");
        JButton rename = new JButton("Rename selected");
        JButton delete = new JButton("Delete selected");
        actions.add(add);
        actions.add(rename);
        actions.add(delete);
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        panel.add(actions, BorderLayout.NORTH);
        panel.add(new JScrollPane(categoriesTable), BorderLayout.CENTER);
        add.addActionListener(event -> {
            String name = JOptionPane.showInputDialog(this, "Category name:");
            if (name != null) perform(() -> repository.addCategory(name), this::refreshAll);
        });
        rename.addActionListener(event -> {
            int row = categoriesTable.getSelectedRow();
            if (row < 0) {
                showMessage("Select a category first.");
                return;
            }
            String name = JOptionPane.showInputDialog(this, "New category name:",
                    categoriesModel.getValueAt(row, 1));
            if (name != null) {
                int id = (int) categoriesModel.getValueAt(row, 0);
                perform(() -> repository.renameCategory(id, name), this::refreshAll);
            }
        });
        delete.addActionListener(event -> deleteCategory());
        return panel;
    }

    private JPanel loansPanel() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton issue = new JButton("Issue book");
        JButton returnBook = new JButton("Return selected");
        JButton refresh = new JButton("Refresh");
        actions.add(issue);
        actions.add(returnBook);
        actions.add(refresh);
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        panel.add(actions, BorderLayout.NORTH);
        panel.add(new JScrollPane(activeTable), BorderLayout.CENTER);
        issue.addActionListener(event -> issueBook());
        returnBook.addActionListener(event -> returnBook());
        refresh.addActionListener(event -> refreshLoans());
        return panel;
    }

    private JPanel historyPanel() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        JButton refresh = new JButton("Refresh history");
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT));
        actions.add(refresh);
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        panel.add(actions, BorderLayout.NORTH);
        panel.add(new JScrollPane(historyTable), BorderLayout.CENTER);
        refresh.addActionListener(event -> refreshHistory());
        return panel;
    }

    private void editBook(LibraryRepository.Book existing) {
        try {
            List<LibraryRepository.Category> categories = repository.categories();
            if (categories.isEmpty()) {
                showMessage("Create a category before adding books.");
                return;
            }
            JTextField isbn = new JTextField(existing == null ? "" : existing.isbn());
            JTextField title = new JTextField(existing == null ? "" : existing.title());
            JTextField author = new JTextField(existing == null ? "" : existing.author());
            JComboBox<LibraryRepository.Category> category = new JComboBox<>(categories.toArray(LibraryRepository.Category[]::new));
            JTextField copies = new JTextField(existing == null ? "1" : Integer.toString(existing.totalCopies()));
            if (existing != null) {
                for (int i = 0; i < category.getItemCount(); i++) {
                    if (category.getItemAt(i).id() == existing.categoryId()) category.setSelectedIndex(i);
                }
            }
            JPanel fields = new JPanel(new GridLayout(0, 2, 8, 8));
            fields.add(new JLabel("ISBN"));
            fields.add(isbn);
            fields.add(new JLabel("Title"));
            fields.add(title);
            fields.add(new JLabel("Author"));
            fields.add(author);
            fields.add(new JLabel("Category"));
            fields.add(category);
            fields.add(new JLabel("Total copies"));
            fields.add(copies);
            int result = JOptionPane.showConfirmDialog(this, fields,
                    existing == null ? "Add book" : "Edit book", JOptionPane.OK_CANCEL_OPTION);
            if (result != JOptionPane.OK_OPTION) return;
            int total = Integer.parseInt(copies.getText().trim());
            LibraryRepository.Category selected = (LibraryRepository.Category) category.getSelectedItem();
            if (selected == null) throw new IllegalArgumentException("Select a category.");
            int id = existing == null ? 0 : existing.id();
            perform(() -> repository.saveBook(new LibraryRepository.Book(id, isbn.getText(), title.getText(),
                    author.getText(), selected.id(), selected.name(), total, 0)), this::refreshAll);
        } catch (NumberFormatException exception) {
            showError("Total copies must be a whole number.");
        } catch (Exception exception) {
            showError(exception);
        }
    }

    private void deleteBook() {
        LibraryRepository.Book book = selectedBook();
        if (book == null) return;
        if (JOptionPane.showConfirmDialog(this, "Delete \"" + book.title() + "\"?",
                "Confirm deletion", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        perform(() -> repository.deleteBook(book.id()), this::refreshAll);
    }

    private void deleteCategory() {
        int row = categoriesTable.getSelectedRow();
        if (row < 0) {
            showMessage("Select a category first.");
            return;
        }
        int id = (int) categoriesModel.getValueAt(row, 0);
        String name = categoriesModel.getValueAt(row, 1).toString();
        if (JOptionPane.showConfirmDialog(this, "Delete category \"" + name + "\"?",
                "Confirm deletion", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        perform(() -> repository.deleteCategory(id), this::refreshAll);
    }

    private void issueBook() {
        try {
            List<LibraryRepository.Book> books = repository.books("");
            books.removeIf(book -> book.availableCopies() < 1);
            if (books.isEmpty()) {
                showMessage("There are no available books to issue.");
                return;
            }
            JComboBox<LibraryRepository.Book> book = new JComboBox<>(books.toArray(LibraryRepository.Book[]::new));
            JTextField studentId = new JTextField();
            JTextField studentName = new JTextField();
            JTextField dueDate = new JTextField(LocalDate.now().plusDays(14).toString());
            JPanel fields = new JPanel(new GridLayout(0, 2, 8, 8));
            fields.add(new JLabel("Book"));
            fields.add(book);
            fields.add(new JLabel("Student ID"));
            fields.add(studentId);
            fields.add(new JLabel("Student name"));
            fields.add(studentName);
            fields.add(new JLabel("Due date (YYYY-MM-DD)"));
            fields.add(dueDate);
            int result = JOptionPane.showConfirmDialog(this, fields, "Issue book", JOptionPane.OK_CANCEL_OPTION);
            if (result != JOptionPane.OK_OPTION) return;
            LibraryRepository.Book selected = (LibraryRepository.Book) book.getSelectedItem();
            if (selected == null) throw new IllegalArgumentException("Select a book.");
            LocalDate due = LocalDate.parse(dueDate.getText().trim());
            perform(() -> repository.issueBook(selected.id(), studentId.getText(), studentName.getText(),
                    LocalDate.now(), due), this::refreshAll);
        } catch (Exception exception) {
            showError(exception);
        }
    }

    private void returnBook() {
        int row = activeTable.getSelectedRow();
        if (row < 0) {
            showMessage("Select an active loan first.");
            return;
        }
        int loanId = (int) activeModel.getValueAt(row, 0);
        perform(() -> {
            double fine = repository.returnBook(loanId, LocalDate.now());
            JOptionPane.showMessageDialog(this, String.format("Book returned. Fine: $%.2f", fine),
                    "Return recorded", JOptionPane.INFORMATION_MESSAGE);
        }, this::refreshAll);
    }

    private LibraryRepository.Book selectedBook() {
        int row = booksTable.getSelectedRow();
        if (row < 0) {
            showMessage("Select a book first.");
            return null;
        }
        int id = (int) booksModel.getValueAt(row, 0);
        try {
            return repository.books("").stream().filter(book -> book.id() == id).findFirst().orElse(null);
        } catch (SQLException exception) {
            showError(exception);
            return null;
        }
    }

    private void refreshAll() {
        refreshBooks();
        refreshCategories();
        refreshLoans();
        refreshHistory();
    }

    private void refreshBooks() {
        try {
            booksModel.setRowCount(0);
            for (LibraryRepository.Book book : repository.books(search.getText())) {
                booksModel.addRow(new Object[]{book.id(), book.isbn(), book.title(), book.author(),
                        book.category(), book.totalCopies(), book.availableCopies()});
            }
        } catch (SQLException exception) {
            showError(exception);
        }
    }

    private void refreshCategories() {
        try {
            categoriesModel.setRowCount(0);
            for (LibraryRepository.Category category : repository.categories()) {
                categoriesModel.addRow(new Object[]{category.id(), category.name()});
            }
        } catch (SQLException exception) {
            showError(exception);
        }
    }

    private void refreshLoans() {
        try {
            activeModel.setRowCount(0);
            for (LibraryRepository.Loan loan : repository.activeLoans()) {
                long lateDays = Math.max(0, java.time.temporal.ChronoUnit.DAYS.between(loan.dueDate(), LocalDate.now()));
                activeModel.addRow(new Object[]{loan.id(), loan.isbn(), loan.title(), loan.studentId(),
                        loan.studentName(), loan.issueDate(), loan.dueDate(), lateDays});
            }
        } catch (SQLException exception) {
            showError(exception);
        }
    }

    private void refreshHistory() {
        try {
            historyModel.setRowCount(0);
            for (LibraryRepository.Loan loan : repository.history()) {
                historyModel.addRow(new Object[]{loan.id(), loan.isbn(), loan.title(), loan.studentId(),
                        loan.studentName(), loan.issueDate(), loan.dueDate(),
                        loan.returnDate() == null ? "Not returned" : loan.returnDate(),
                        String.format("$%.2f", loan.fine())});
            }
        } catch (SQLException exception) {
            showError(exception);
        }
    }

    private void perform(SqlAction action, Runnable onSuccess) {
        try {
            action.run();
            onSuccess.run();
        } catch (Exception exception) {
            showError(exception);
        }
    }

    private void showError(Exception exception) {
        showError(exception.getMessage() == null ? exception.toString() : exception.getMessage());
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "Operation failed", JOptionPane.ERROR_MESSAGE);
    }

    private void showMessage(String message) {
        JOptionPane.showMessageDialog(this, message, "Library Management System", JOptionPane.INFORMATION_MESSAGE);
    }

    private static DefaultTableModel model(String... columns) {
        return new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
    }

    @FunctionalInterface
    private interface SqlAction {
        void run() throws Exception;
    }
}
