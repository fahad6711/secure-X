package ui;

import auth.AuthManager;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

public class SetupView {

    private VBox root = new VBox(15);
    private AuthManager auth = new AuthManager();
    private Stage stage;

    public SetupView(Stage stage) {

        this.stage = stage;

        root.setAlignment(Pos.CENTER);
        root.setMaxWidth(400);

        PasswordField master = new PasswordField();
        master.setPromptText("Create Master Password");

        PasswordField confirm = new PasswordField();
        confirm.setPromptText("Confirm Master Password");

        Button create = new Button("Create Vault");
        Label status = new Label();
        status.setStyle("-fx-text-fill:#ff7070; -fx-font-size:13px;");

        root.getChildren().addAll(master, confirm, status, create);

        create.setOnAction(e -> {
            status.setText("");

            try {
                String password = master.getText() == null ? "" : master.getText();
                String confirmPassword = confirm.getText() == null ? "" : confirm.getText();
                if (!password.equals(confirmPassword)) {
                    status.setText("Master passwords do not match.");
                    return;
                }

                String recoveryKey = auth.createAuth(password);

                Alert keyAlert = new Alert(Alert.AlertType.WARNING);
                keyAlert.setTitle("Save Recovery Key");
                keyAlert.setHeaderText("Save this key. It cannot be recovered.");
                keyAlert.setContentText("This key is required to reset your master password.");

                TextArea keyArea = new TextArea(recoveryKey);
                keyArea.setEditable(false);
                keyArea.setWrapText(true);
                keyArea.setPrefRowCount(2);
                keyArea.setMaxWidth(Double.MAX_VALUE);
                keyAlert.getDialogPane().setExpandableContent(keyArea);
                keyAlert.getDialogPane().setExpanded(true);
                keyAlert.showAndWait();

                LoginView login = new LoginView(stage);

                stage.getScene().setRoot(login.getRoot());

            } catch (IllegalArgumentException ex) {
                status.setText(ex.getMessage());
            } catch (Exception ex) {
                status.setText("Setup failed. Please try again.");
            }

        });
    }

    public Parent getRoot() {
        return root;
    }
}
