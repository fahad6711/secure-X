package ui;

import auth.AuthManager;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

public class ForgotPasswordController {

    public static void show(Stage owner, AuthManager auth) {
        Stage dialog = new Stage();
        dialog.initOwner(owner);
        dialog.initModality(Modality.WINDOW_MODAL);
        dialog.setTitle("Forgot Password");
        dialog.setResizable(false);

        TextField recoveryKeyField = new TextField();
        recoveryKeyField.setPromptText("Recovery Key");

        PasswordField newPasswordField = new PasswordField();
        newPasswordField.setPromptText("New Master Password");

        PasswordField confirmField = new PasswordField();
        confirmField.setPromptText("Confirm New Password");

        Label status = new Label();
        status.setStyle("-fx-text-fill:#ff7070; -fx-font-size:13px;");

        Button reset = new Button("Reset Password");
        reset.setMaxWidth(Double.MAX_VALUE);
        Button cancel = new Button("Cancel");
        cancel.setMaxWidth(Double.MAX_VALUE);

        cancel.setOnAction(e -> dialog.close());

        reset.setOnAction(e -> {
            status.setText("");

            String recoveryKey = recoveryKeyField.getText() == null ? "" : recoveryKeyField.getText();
            String newPassword = newPasswordField.getText() == null ? "" : newPasswordField.getText();
            String confirm = confirmField.getText() == null ? "" : confirmField.getText();

            if (recoveryKey.trim().isEmpty()) {
                status.setText("Recovery key cannot be empty.");
                return;
            }
            if (newPassword.trim().isEmpty()) {
                status.setText("New master password cannot be empty.");
                return;
            }
            if (!newPassword.equals(confirm)) {
                status.setText("New passwords do not match.");
                return;
            }

            Alert confirmReset = new Alert(
                    Alert.AlertType.CONFIRMATION,
                    "This will reset your master password while keeping existing vault data.",
                    ButtonType.OK,
                    ButtonType.CANCEL
            );
            confirmReset.setTitle("Confirm Reset");
            confirmReset.setHeaderText("Reset Master Password");
            if (confirmReset.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
                return;
            }

            reset.setDisable(true);
            cancel.setDisable(true);
            Task<Void> task = new Task<>() {
                @Override
                protected Void call() throws Exception {
                    auth.resetMasterPasswordWithRecoveryKey(recoveryKey, newPassword);
                    return null;
                }
            };

            task.setOnSucceeded(ev -> {
                reset.setDisable(false);
                cancel.setDisable(false);
                new Alert(Alert.AlertType.INFORMATION, "Password reset completed. You can now log in with the new password.")
                        .showAndWait();
                dialog.close();
            });
            task.setOnFailed(ev -> {
                reset.setDisable(false);
                cancel.setDisable(false);
                Throwable ex = task.getException();
                if (ex instanceof IllegalArgumentException) {
                    status.setText("Reset failed.");
                    return;
                }
                String msg = ex == null ? "Reset failed." : ex.getMessage();
                status.setText(msg == null || msg.isBlank() ? "Reset failed." : msg);
            });

            Thread worker = new Thread(task, "forgot-password-reset");
            worker.setDaemon(true);
            worker.start();
        });

        VBox root = new VBox(10,
                new Label("Enter recovery key to reset your master password."),
                recoveryKeyField,
                newPasswordField,
                confirmField,
                status,
                reset,
                cancel
        );
        root.setPadding(new Insets(16));
        root.setAlignment(Pos.CENTER_LEFT);
        root.setPrefWidth(480);

        dialog.setScene(new Scene(root));
        dialog.setOnShown(ev -> {
            centerDialog(dialog, owner);
            Platform.runLater(recoveryKeyField::requestFocus);
        });

        try {
            if (!auth.hasRecoveryKeyConfigured()) {
                new Alert(Alert.AlertType.ERROR, "Recovery key reset is not available for this vault.").showAndWait();
                return;
            }
            dialog.showAndWait();
        } catch (Exception ex) {
            new Alert(Alert.AlertType.ERROR, "Unable to open recovery screen: " + ex.getMessage()).showAndWait();
        }
    }

    private static void centerDialog(Stage dialog, Stage owner) {
        Window ownerWindow = owner.getScene() == null ? owner : owner.getScene().getWindow();
        if (ownerWindow == null) {
            return;
        }
        double x = ownerWindow.getX() + (ownerWindow.getWidth() - dialog.getWidth()) / 2.0;
        double y = ownerWindow.getY() + (ownerWindow.getHeight() - dialog.getHeight()) / 2.0;
        dialog.setX(Math.max(0, x));
        dialog.setY(Math.max(0, y));
    }
}
