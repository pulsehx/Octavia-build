package cz.octavia.launcher;

import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

public class MusicListenerService extends NotificationListenerService {

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        // Slouží k aktivaci přístupu k mediálním relacím na Androidu 12+
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        // Bez zásahu kvůli minimální zátěži paměti
    }
}
