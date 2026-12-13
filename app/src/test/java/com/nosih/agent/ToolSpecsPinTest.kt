package com.nosih.agent

import com.nosih.chat.ConversationSearch
import com.nosih.memory.InMemoryMemoryStore
import com.nosih.model.ToolSpec
import com.nosih.phone.AlarmSource
import com.nosih.phone.AlarmTool
import com.nosih.phone.CalendarSource
import com.nosih.phone.CalendarTool
import com.nosih.phone.CallLogSource
import com.nosih.phone.CallLogTool
import com.nosih.phone.CallSource
import com.nosih.phone.CallTool
import com.nosih.phone.ContactAdder
import com.nosih.phone.ContactWriter
import com.nosih.phone.ContactsSource
import com.nosih.phone.ContactsTool
import com.nosih.phone.ControlsSource
import com.nosih.phone.ControlsTool
import com.nosih.phone.LocationSource
import com.nosih.phone.LocationTool
import com.nosih.phone.NotificationSource
import com.nosih.phone.NotificationTool
import com.nosih.phone.PhotoSource
import com.nosih.phone.PhotosTool
import com.nosih.phone.PlaceSearch
import com.nosih.phone.RecipientResolver
import com.nosih.phone.SmsSource
import com.nosih.phone.SmsTool
import com.nosih.routine.ReminderScheduler
import com.nosih.screen.ScreenSnapshot
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.lang.reflect.Proxy
import java.security.MessageDigest

/**
 * Pins the tool list the model sees: names, order, descriptions and schemas. They are part of the prompt and
 * its cache, so a refactor of how tools are declared must not change a byte of them. When a tool really
 * changes, update the expected names and hashes here on purpose.
 */
class ToolSpecsPinTest {
    /** A source that is never called: the tools are only built so that their specs are offered. */
    private inline fun <reified T> stub(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, _, _ -> null } as T

    private fun device() = FakeDeviceController(listOf(ScreenSnapshot("com.app", 1080, 2400, emptyList())))

    private val connector = object : ConnectorTools {
        override val specs = listOf(ToolSpec("mcp__notion__search", "Search", JsonObject(emptyMap())))
        override fun handles(name: String) = name == "mcp__notion__search"
        override suspend fun call(name: String, args: JsonObject, gate: UserGate) = ToolResult("", null, null, null)
    }

    /** Every optional part present: the longest tool list a run can have. */
    private fun full() = ToolExecutor(
        device(), FakeUserGate(),
        memory = MemoryAccess(InMemoryMemoryStore(), ConversationSearch { _, _, _ -> emptyList() }),
        phone = PhoneAccess(
            LocationTool(stub<LocationSource>()), stub<PlaceSearch>(), stub<ReminderScheduler>(),
            contacts = ContactsTool(stub<ContactsSource>()),
            calendar = CalendarTool(stub<CalendarSource>()) { emptyList() },
            alarms = AlarmTool(stub<AlarmSource>()),
            photos = PhotosTool(stub<PhotoSource>(), null, { emptyList() }),
            calls = CallTool(stub<CallSource>(), RecipientResolver(stub<ContactsSource>())),
            controls = ControlsTool(stub<ControlsSource>()),
            callLog = CallLogTool(stub<CallLogSource>()),
            contactAdder = ContactAdder(stub<ContactWriter>()),
        ),
        connectors = connector,
        messaging = MessagingAccess(NotificationTool(stub<NotificationSource>()), SmsTool(stub<SmsSource>())),
        routines = RoutineAccess(null, null),
    )

    private fun hash(specs: List<ToolSpec>): String {
        val text = specs.joinToString("\u0002") { "${it.name}\u0001${it.description}\u0001${it.parameters}" }
        return MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    @Test fun fullToolListIsPinned() {
        val specs = full().specs
        assertEquals(FULL_NAMES, specs.map { it.name })
        assertEquals(FULL_HASH, hash(specs))
    }

    @Test fun noToolTellsTheModelToWriteKorean() {
        for (s in full().specs) assertFalse(s.name, "${s.description}${s.parameters}".contains("in Korean"))
    }

    @Test fun bareToolListIsPinned() {
        val specs = ToolExecutor(device(), FakeUserGate()).specs
        assertEquals(BARE_NAMES, specs.map { it.name })
        assertEquals(BARE_HASH, hash(specs))
    }

    private companion object {
        val BARE_NAMES = listOf(
            "tap", "long_press", "type_text", "scroll", "swipe", "pinch", "rotate", "two_finger_swipe", "press_key", "open_app", "open_uri", "list_apps",
            "screenshot", "wait", "batch", "delegate", "get_screen",
            "list_dir", "search_files", "file_info", "mkdir", "move_file", "move_files", "copy_file", "rename_file", "trash_files",
            "ask_user", "hand_to_user", "open_route", "show_card", "finish", "update_plan", "note_outcome",
        )
        val FULL_NAMES = listOf(
            "tap", "long_press", "type_text", "scroll", "swipe", "pinch", "rotate", "two_finger_swipe", "press_key", "open_app", "open_uri", "list_apps",
            "screenshot", "wait", "batch", "delegate", "get_screen",
            "list_dir", "search_files", "file_info", "mkdir", "move_file", "move_files", "copy_file", "rename_file", "trash_files",
            "ask_user", "hand_to_user",
            "remember", "forget", "recall", "search_conversations",
            "get_location", "geocode", "open_route", "remind_at", "find_contact", "call", "calendar_list", "calendar_add",
            "next_alarm", "set_alarm", "set_timer", "photos_find", "photos_look", "photos_album", "set_wallpaper",
            "make_routine", "show_card", "finish",
            "notifications_recent", "dismiss_notifications", "sms_search", "send_sms",
            "update_plan",
            "flashlight", "set_volume", "media_control", "device_status", "set_do_not_disturb", "recent_calls", "add_contact",
            "note_outcome",
            "mcp__notion__search",
        )
        const val BARE_HASH = "268036fae1c9bccb942320b5bf5ba4e2999fce0342c4dea2798dbb2853524f4b"
        const val FULL_HASH = "c102fbaddf2880222066a9f6e075ddf1adc2982397b76170fefb0e3c3730f196"
    }
}
