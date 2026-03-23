package ui;

import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import security.PasswordGenerator;
import service.VaultManager;

public class AddCredentialDialog extends Dialog<Void> {

    public AddCredentialDialog(VaultManager manager) {

        setTitle("Add Credential");

        /* Fields */

        TextField service = new TextField();
        service.setPromptText("Service");

        TextField username = new TextField();
        username.setPromptText("Username");

        PasswordField password = new PasswordField();
        password.setPromptText("Password");

        TextField visiblePassword = new TextField();
        visiblePassword.setPromptText("Password");
        visiblePassword.setManaged(false);
        visiblePassword.setVisible(false);
        visiblePassword.textProperty().bindBidirectional(password.textProperty());

        Button generate = new Button("Generate Password");
        Button holdToShow = new Button("Hold");

        generate.setOnAction(e ->
                password.setText(
                        PasswordGenerator.generate(16)
                )
        );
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

        /* Layout */

        VBox layout = new VBox(15);
        layout.setAlignment(Pos.CENTER);
        layout.setMaxWidth(350);

        service.setMaxWidth(Double.MAX_VALUE);
        username.setMaxWidth(Double.MAX_VALUE);
        password.setMaxWidth(Double.MAX_VALUE);
        visiblePassword.setMaxWidth(Double.MAX_VALUE);
        generate.setMaxWidth(Double.MAX_VALUE);
        holdToShow.setMaxWidth(Double.MAX_VALUE);

        javafx.scene.layout.StackPane passwordStack = new javafx.scene.layout.StackPane(password, visiblePassword);

        layout.getChildren().addAll(
                new Label("New Credential"),
                service,
                username,
                passwordStack,
                holdToShow,
                generate
        );

        /* Apply layout */

        getDialogPane().setContent(layout);

        /* Dark theme */

        getDialogPane().setStyle(
                "-fx-background-color:#0f0f10;"
        );

        /* Buttons */

        ButtonType addButton =
                new ButtonType("Add", ButtonBar.ButtonData.OK_DONE);

        getDialogPane().getButtonTypes().add(addButton);

        setResultConverter(button -> {

            if (button == addButton) {

                try {

                    manager.add(
                            service.getText(),
                            username.getText(),
                            password.getText()
                    );

                } catch (Exception ex) {
                    ex.printStackTrace();
                }

            }

            return null;
        });
    }
}
