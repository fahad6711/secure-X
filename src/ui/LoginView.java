package ui;

import auth.AuthManager;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import service.VaultManager;

import javax.crypto.SecretKey;

public class LoginView {

    private BorderPane root = new BorderPane();
    private AuthManager auth = new AuthManager();
    private Stage stage;

    public LoginView(Stage stage) {

        this.stage = stage;

        root.setTop(createTitleBar());
        root.setCenter(createLoginPanel());
    }

    private HBox createTitleBar() {

        Label title = new Label("PASSX");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button min = new Button("-");
        Button max = new Button("□");
        Button close = new Button("X");

        min.setOnAction(e -> stage.setIconified(true));
        max.setOnAction(e -> stage.setMaximized(!stage.isMaximized()));
        close.setOnAction(e -> stage.close());

        HBox bar = new HBox(10, title, spacer, min, max, close);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setStyle("-fx-padding:10;");

        return bar;
    }

    private Parent createLoginPanel() {

        VBox box = new VBox(20);
        box.setAlignment(Pos.CENTER);
        box.setMaxWidth(400);
        box.setFillWidth(true);

        Label title = new Label("Secure X Vault");

        PasswordField password = new PasswordField();
        password.setPromptText("Master Password");
        password.setMaxWidth(Double.MAX_VALUE);

        TextField visiblePassword = new TextField();
        visiblePassword.setPromptText("Master Password");
        visiblePassword.setMaxWidth(Double.MAX_VALUE);
        visiblePassword.setManaged(false);
        visiblePassword.setVisible(false);
        visiblePassword.textProperty().bindBidirectional(password.textProperty());

        StackPane passwordStack = new StackPane(password, visiblePassword);
        HBox.setHgrow(passwordStack, Priority.ALWAYS);

        Button holdToShow = new Button("Hold");
        holdToShow.setOnMousePressed(e -> {
            visiblePassword.setManaged(true);
            visiblePassword.setVisible(true);
            password.setManaged(false);
            password.setVisible(false);
        });
        holdToShow.setOnMouseReleased(e -> {
            visiblePassword.setManaged(false);
            visiblePassword.setVisible(false);
            password.setManaged(true);
            password.setVisible(true);
        });
        holdToShow.setOnMouseExited(e -> {
            visiblePassword.setManaged(false);
            visiblePassword.setVisible(false);
            password.setManaged(true);
            password.setVisible(true);
        });

        HBox passwordRow = new HBox(10, passwordStack, holdToShow);
        passwordRow.setAlignment(Pos.CENTER);

        Label status = new Label();
        status.setStyle("-fx-text-fill:#ff7070; -fx-font-size:13px;");

        Button login = new Button("Login");
        login.setMaxWidth(Double.MAX_VALUE);
        Hyperlink forgotPassword = new Hyperlink("Forgot Password?");

        login.setOnAction(e -> {
            status.setText("");

            try {

                if (!auth.verifyPassword(password.getText())) {
                    status.setText("Invalid master password.");
                    return;
                }

                SecretKey key =
                        auth.deriveVaultKey(password.getText());

                String migrationRecoveryKey = auth.consumeMigrationRecoveryKey();
                if (migrationRecoveryKey != null) {
                    Alert keyAlert = new Alert(Alert.AlertType.WARNING);
                    keyAlert.setTitle("Migration Complete");
                    keyAlert.setHeaderText("Save your new Recovery Key. It cannot be recovered.");
                    keyAlert.setContentText("Your vault was securely upgraded to VEK-based encryption.");
                    TextArea keyArea = new TextArea(migrationRecoveryKey);
                    keyArea.setEditable(false);
                    keyArea.setWrapText(true);
                    keyArea.setPrefRowCount(2);
                    keyAlert.getDialogPane().setExpandableContent(keyArea);
                    keyAlert.getDialogPane().setExpanded(true);
                    keyAlert.showAndWait();
                }

                VaultManager manager =
                        new VaultManager(key);

                DashboardView dash =
                        new DashboardView(stage, manager);

                stage.getScene().setRoot(dash.getRoot());

            } catch (IllegalStateException ex) {
                status.setText(ex.getMessage());
            } catch (Exception ex) {
                new Alert(Alert.AlertType.ERROR, "Login failed: " + ex.getMessage()).showAndWait();
            }

        });

        forgotPassword.setOnAction(e -> ForgotPasswordController.show(stage, auth));

        box.getChildren().addAll(title, passwordRow, status, login, forgotPassword);

        StackPane center = new StackPane(box);
        center.setAlignment(Pos.CENTER);

        return center;
    }

    public Parent getRoot() {
        return root;
    }
}
