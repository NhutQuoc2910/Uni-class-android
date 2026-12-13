package com.ppquang06.uniclassapp.ui.common.notifications;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.model.response.NotificationItemResponse;

import org.junit.Test;

public class NotificationNavigationTest {
    private static final String CLASS_ID = "12345678-1234-1234-1234-123456789abc";
    private static final String ITEM_ID = "23456789-2345-2345-2345-23456789abcd";

    @Test
    public void opensTheResourceForTheCurrentRole() {
        assertRoute("ASSIGNMENT", false, R.id.nav_student_assignment_detail);
        assertRoute("ASSIGNMENT", true, R.id.nav_lecturer_assignment_submissions);
        assertRoute("SUBMISSION", true, R.id.nav_lecturer_assignment_submissions);
        assertRoute("ATTENDANCE", false, R.id.nav_student_attendance);
        assertRoute("ATTENDANCE", true, R.id.nav_lecturer_attendance_live);
        assertRoute("MATERIAL", false, R.id.nav_student_class_detail);
        assertRoute("ANNOUNCEMENT", true, R.id.nav_lecturer_class_detail);
        assertRoute("SCHEDULE", false, R.id.nav_student_semester_schedule);
        assertRoute("SCHEDULE", true, R.id.nav_lecturer_semester_schedule);
    }

    @Test
    public void usesTheKnownClassWhenSpecificTargetCannotBeOpened() {
        NotificationItemResponse item = item("SUBMISSION", "invalid");
        NotificationNavigation.Route fallback = NotificationNavigation.resolve(item, false);
        assertEquals(R.id.nav_student_class_detail, fallback.destination);
        assertEquals(CLASS_ID, fallback.classId);
        assertNull(fallback.itemId);
        assertEquals("CLASS", fallback.type);
        assertEquals(R.id.nav_lecturer_class_detail,
                NotificationNavigation.resolve(item("OTHER", ITEM_ID), true).destination);
    }

    @Test
    public void onlyUsesRecognizedLegacyReferencesWithValidIds() {
        NotificationItemResponse item = new NotificationItemResponse();
        item.setId("att-" + ITEM_ID);
        assertEquals(R.id.nav_student_attendance, NotificationNavigation.resolve(item, false).destination);
        item.setId("urgent-" + ITEM_ID);
        assertEquals(ITEM_ID, NotificationNavigation.resolve(item, false).itemId);
        item.setId("grade-" + ITEM_ID);
        assertNull(NotificationNavigation.resolve(item, false));
        item.setId("att-1-1-1-1-1");
        assertNull(NotificationNavigation.resolve(item, false));
        assertTrue(NotificationNavigation.isAttendance(item("ATTENDANCE", ITEM_ID)));
    }

    private static void assertRoute(String type, boolean lecturer, int destination) {
        NotificationNavigation.Route route = NotificationNavigation.resolve(item(type, ITEM_ID), lecturer);
        assertEquals(destination, route.destination);
        assertEquals(type, route.type);
        assertEquals(CLASS_ID, route.classId);
        assertEquals(ITEM_ID, route.itemId);
    }

    private static NotificationItemResponse item(String type, String itemId) {
        NotificationItemResponse item = new NotificationItemResponse();
        item.setTarget(new NotificationItemResponse.Target(type, CLASS_ID, itemId));
        return item;
    }
}
