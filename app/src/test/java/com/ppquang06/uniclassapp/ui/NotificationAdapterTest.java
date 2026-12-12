package com.ppquang06.uniclassapp.ui;

import static org.junit.Assert.*;

import com.ppquang06.uniclassapp.data.model.response.ClassDetailResponse;
import com.ppquang06.uniclassapp.data.model.response.NotificationItemResponse;
import com.ppquang06.uniclassapp.ui.common.adapter.NotificationAdapter;

import org.junit.Test;

import java.util.Collections;
import java.util.List;

public class NotificationAdapterTest {
    @Test
    public void testNotificationAdapter_deleteButtonVisibilityLogic() {
        NotificationAdapter.OnDeleteNotificationListener deleteListener = item -> {};

        // delete listener set -> shows delete button
        assertTrue(NotificationAdapter.shouldShowDelete(deleteListener));

        // null delete listener -> hides delete button
        assertFalse(NotificationAdapter.shouldShowDelete(null));
    }

    @Test
    public void testNotificationAdapter_listenersSetters() {
        NotificationAdapter adapter = new NotificationAdapter();
        assertNull(adapter.getOnDeleteNotificationListener());
        assertNull(adapter.getOnNotificationClickListener());

        NotificationAdapter.OnDeleteNotificationListener deleteListener = item -> {};
        NotificationAdapter.OnNotificationClickListener clickListener = item -> {};

        adapter.setOnDeleteNotificationListener(deleteListener);
        adapter.setOnNotificationClickListener(clickListener);

        assertEquals(deleteListener, adapter.getOnDeleteNotificationListener());
        assertEquals(clickListener, adapter.getOnNotificationClickListener());
    }

    @Test
    public void testNotificationAdapter_fromAnnouncementMapping() {
        ClassDetailResponse.AnnouncementItem announcement = new ClassDetailResponse.AnnouncementItem();
        announcement.setId("att-session-uuid-123");
        announcement.setTitle("Điểm danh đang mở");
        announcement.setContent("Phiên điểm danh đang mở. Mở ứng dụng để điểm danh.");
        announcement.setUrgent(true);
        announcement.setUnread(true);
        announcement.setCreatedAt("2026-11-06T12:00:00Z");

        NotificationItemResponse mapped = NotificationAdapter.fromAnnouncement(announcement, "NT118");
        assertEquals("att-session-uuid-123", mapped.getId());
        assertEquals("Điểm danh đang mở", mapped.getTitle());
        assertEquals("Phiên điểm danh đang mở. Mở ứng dụng để điểm danh.", mapped.getBody());
        assertEquals("NT118", mapped.getCourseCode());
        assertEquals("URGENT", mapped.getCategory());
        assertTrue(mapped.isUnread());

        // Also test mapping a list
        List<NotificationItemResponse> list = NotificationAdapter.fromAnnouncements(
                Collections.singletonList(announcement),
                "NT118"
        );
        assertEquals(1, list.size());
        assertEquals("att-session-uuid-123", list.get(0).getId());

    }
}
