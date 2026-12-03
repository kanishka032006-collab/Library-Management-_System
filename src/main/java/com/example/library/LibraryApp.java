package com.example.library;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

public final class LibraryApp {
    private LibraryApp() {
    }

    public static void main(String[] args) {
        try {
            Database.initialize();
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception exception) {
            JOptionPane.showMessageDialog(null, exception.getMessage(), "Startup error",
                    JOptionPane.ERROR_MESSAGE);
            return;
        }

        SwingUtilities.invokeLater(() -> new LoginFrame().setVisible(true));
    }
}
