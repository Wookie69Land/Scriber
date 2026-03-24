package p2p.chat;

import java.security.PublicKey;

import javafx.collections.ObservableList;

/**
 * A background task that periodically checks the online status of contacts.
 */
public class StatusChecker implements Runnable {

    private final ObservableList<Contact> contacts;

    public StatusChecker(ObservableList<Contact> contacts) {
        this.contacts = contacts;
    }

    @Override
    public void run() {
        for (Contact contact : contacts) {
            try {
                PublicKey remotePublicKey = P2PClient.fetchPublicKey(contact.getIpAddress(), contact.getPort());

                if (contact.getPublicKey() == null) {
                    contact.setPublicKey(remotePublicKey);
                    contact.setKeyMismatch(false);
                    contact.setStatus(Contact.Status.AWAY);
                    continue;
                }

                if (contact.isPublicKeyVerified()) {
                    boolean trustedMatch = SecurityManager.publicKeysEqual(contact.getPublicKey(), remotePublicKey);
                    contact.setKeyMismatch(!trustedMatch);
                    contact.setStatus(trustedMatch ? Contact.Status.ONLINE : Contact.Status.AWAY);
                    continue;
                }

                if (!SecurityManager.publicKeysEqual(contact.getPublicKey(), remotePublicKey)) {
                    contact.setPublicKey(remotePublicKey);
                }

                contact.setKeyMismatch(false);
                contact.setStatus(Contact.Status.AWAY);
            } catch (Exception e) {
                contact.setKeyMismatch(false);
                contact.setStatus(Contact.Status.OFFLINE);
            }
        }
    }
}
