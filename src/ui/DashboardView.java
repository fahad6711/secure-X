package ui;

import backup.BackupService;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import service.VaultManager;
import storage.Credential;

import java.util.List;
import java.util.Optional;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;

public class DashboardView {

    private BorderPane root = new BorderPane();
    private VBox credentialList = new VBox(10);

    private VaultManager manager;
    private Stage stage;

    public DashboardView(Stage stage, VaultManager manager) {

        this.stage = stage;
        this.manager = manager;

        credentialList.setAlignment(Pos.TOP_CENTER);

        root.setTop(createTitleBar());
        root.setCenter(createMainPanel());

        refresh(manager.getAll());
    }

    private HBox createTitleBar() {

        Label title = new Label("PASSX VAULT");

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
        bar.setPadding(new Insets(10));

        return bar;
    }

    private VBox createMainPanel() {

        TextField search = new TextField();
        search.setPromptText("Search credentials");

        Button add = new Button("Add");
        Button backup = new Button("Backup");
        Button restore = new Button("Restore");

        HBox controls = new HBox(10, search, add, backup, restore);
        controls.setAlignment(Pos.CENTER);

        VBox container = new VBox(20, controls, credentialList);
        container.setAlignment(Pos.TOP_CENTER);
        container.setPadding(new Insets(20));

        search.textProperty().addListener((obs, o, n) ->
                refresh(manager.search(n)));

        add.setOnAction(e -> {

            AddCredentialDialog dialog =
                    new AddCredentialDialog(manager);

            dialog.showAndWait();

            refresh(manager.getAll());
        });

        backup.setOnAction(e -> {

            try {
                BackupService.BackupEntry entry = BackupService.exportBackup();
                new Alert(Alert.AlertType.INFORMATION, "Backup created: " + entry.getFileName()).showAndWait();
            } catch (Exception ex) {
                new Alert(Alert.AlertType.ERROR, "Backup failed: " + ex.getMessage()).showAndWait();
            }

        });

        restore.setOnAction(e -> {

            try {
                List<BackupService.BackupEntry> backups = BackupService.listBackups();
                if (backups.isEmpty()) {
                    new Alert(Alert.AlertType.INFORMATION, "No backups available.").showAndWait();
                    return;
                }

                ChoiceDialog<BackupService.BackupEntry> dialog =
                        new ChoiceDialog<>(backups.get(0), backups);
                dialog.setTitle("Restore Backup");
                dialog.setHeaderText("Select backup snapshot");
                dialog.setContentText("Backup:");

                Optional<BackupService.BackupEntry> selected = dialog.showAndWait();
                if (selected.isEmpty()) {
                    return;
                }

                Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                        "Restore selected backup and overwrite current vault?",
                        ButtonType.YES, ButtonType.NO);
                confirm.setTitle("Confirm Restore");
                Optional<ButtonType> choice = confirm.showAndWait();
                if (choice.isEmpty() || choice.get() != ButtonType.YES) {
                    return;
                }

                BackupService.restoreBackup(selected.get());
                manager.reload();
                refresh(manager.getAll());
                new Alert(Alert.AlertType.INFORMATION, "Backup restored.").showAndWait();

            } catch (Exception ex) {
                new Alert(Alert.AlertType.ERROR, "Restore failed: " + ex.getMessage()).showAndWait();
            }
        });

        return container;
    }

    private void refresh(List<Credential> creds) {

        credentialList.getChildren().clear();

        for (Credential c : creds) {

            Label service = new Label(c.getService());
            Label user = new Label(c.getUsername());
            Label pass = new Label("••••••");

            Button copy = new Button("Copy");
            Button reveal = new Button("Hold");
            Button delete = new Button("Delete");

            copy.setOnAction(e -> {
                ClipboardContent content = new ClipboardContent();
                content.putString(c.getPassword());
                Clipboard.getSystemClipboard().setContent(content);
            });

            reveal.setOnMousePressed(e -> pass.setText(c.getPassword()));
            reveal.setOnMouseReleased(e -> pass.setText("••••••"));
            reveal.setOnMouseExited(e -> pass.setText("••••••"));

            delete.setOnAction(e -> {

                try {

                    manager.delete(c);
                    refresh(manager.getAll());

                } catch (Exception ex) {
                    ex.printStackTrace();
                }

            });

            HBox card = new HBox(20, service, user, pass, reveal, copy, delete);
            card.setAlignment(Pos.CENTER);
            card.getStyleClass().add("card");

            credentialList.getChildren().add(card);
        }
    }

    public Parent getRoot() {
        return root;
    }
}
