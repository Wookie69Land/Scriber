package p2p.chat;

import javafx.fxml.FXML;
import javafx.scene.control.TextField;

public class ContactDialogController {

    @FXML
    private TextField nameField;

    @FXML
    private TextField ipField;

    @FXML
    private TextField portField;

    /**
     * Pre-fills the dialog fields with data from an existing contact.
     * Used for editing a contact.
     * @param contact The contact to edit.
     */
    public void editContact(Contact contact) {
        nameField.setText(contact.getName());
        ipField.setText(contact.getIpAddress());
        portField.setText(String.valueOf(contact.getPort()));
    }

    /**
     * Gathers the data from the dialog fields and creates a new Contact object.
     * This should be called only after validation has succeeded.
     * @return A new Contact object.
     */
    public Contact processResult() {
        String name = nameField.getText().trim();
        String ip = ipField.getText().trim();
        int port = Integer.parseInt(portField.getText().trim());
        // Public key is null for now
        return new Contact(name, ip, port, null);
    }

    /**
     * Validates the user input in the dialog fields.
     * @return An error message string if validation fails, otherwise null.
     */
    public String validateInput() {
        String name = nameField.getText().trim();
        String ip = ipField.getText().trim();
        String portStr = portField.getText().trim();

        if (name.isEmpty()) {
            return "Name field cannot be empty.";
        }
        if (ip.isEmpty()) {
            return "IP Address field cannot be empty.";
        }
        // A simple regex for IP could be added here, but skipping for now.
        if (portStr.isEmpty()) {
            return "Port field cannot be empty.";
        }

        try {
            int port = Integer.parseInt(portStr);
            if (port < 1 || port > 65535) {
                return "Port must be a number between 1 and 65535.";
            }
        } catch (NumberFormatException e) {
            return "Port must be a valid number.";
        }

        return null; // All validation passed
    }
}
