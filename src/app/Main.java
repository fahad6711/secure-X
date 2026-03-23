package app;

import auth.AuthManager;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;
import ui.LoginView;
import ui.SetupView;

public class Main extends Application {

    @Override
    public void start(Stage stage) {

        AuthManager auth = new AuthManager();

        Scene scene;

        if (!auth.authExists()) {
            scene = new Scene(new SetupView(stage).getRoot(), 900, 600);
        } else {
            scene = new Scene(new LoginView(stage).getRoot(), 900, 600);
        }

        scene.getStylesheets().add("file:src/resources/theme.css");

        stage.setTitle("PassX Password Manager");
        stage.setMinWidth(700);
        stage.setMinHeight(500);
        stage.setScene(scene);
        stage.show();
    }

    public static void main(String[] args) {
        launch();
    }
}
