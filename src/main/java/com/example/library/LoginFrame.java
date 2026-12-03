package com.example.library;

import javax.swing.*;
import java.awt.*;
import java.util.Arrays;

final class LoginFrame extends JFrame {
    LoginFrame() {
        super("Library Management System - Admin Login");
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        setSize(380, 240);
        setResizable(false);
        setLocationRelativeTo(null);

        JTextField username = new JTextField("admin", 18);
        JPasswordField password = new JPasswordField(18);
        JButton login = new JButton("Sign in");
        JPanel fields = new JPanel(new GridLayout(0, 2, 8, 12));
        fields.add(new JLabel("Username"));
        fields.add(username);
        fields.add(new JLabel("Password"));
        fields.add(password);
        JPanel content = new JPanel(new BorderLayout(12, 16));
        content.setBorder(BorderFactory.createEmptyBorder(24, 28, 24, 28));
        content.add(new JLabel("Administrator sign-in", SwingConstants.CENTER), BorderLayout.NORTH);
        content.add(fields, BorderLayout.CENTER);
        content.add(login, BorderLayout.SOUTH);
        setContentPane(content);

        Runnable authenticate = () -> {
            char[] secret = password.getPassword();
            try {
                if (Database.authenticate(username.getText(), secret)) {
                    dispose();
                    new MainFrame().setVisible(true);
                } else {
                    JOptionPane.showMessageDialog(this, "Invalid username or password.",
                            "Sign-in failed", JOptionPane.WARNING_MESSAGE);
                    password.setText("");
                }
            } catch (Exception exception) {
                showError(exception);
            } finally {
                Arrays.fill(secret, '\0');
            }
        };
        login.addActionListener(event -> authenticate.run());
        password.addActionListener(event -> authenticate.run());
    }

    private void showError(Exception exception) {
        JOptionPane.showMessageDialog(this, exception.getMessage(), "Database error",
                JOptionPane.ERROR_MESSAGE);
    }
}
