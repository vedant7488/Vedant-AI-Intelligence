package com.vedant.aiintelligence

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.graphics.Color
import android.view.Gravity
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Owner-controlled reminder history stored through the caller's encrypted preferences.
 * ChatGPT reminders are separate and are not automatically synchronized.
 */
object ReminderCenter {
    private const val KEY = "local_reminder_center_v2"
    private val dateFormat = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())

    private data class Reminder(
        val id: Long,
        val title: String,
        val originalDue: Long,
        val due: Long,
        val completedAt: Long? = null
    ) {
        val completed: Boolean get() = completedAt != null
    }

    private fun load(prefs: android.content.SharedPreferences): MutableList<Reminder> {
        val result = mutableListOf<Reminder>()
        val raw = prefs.getString(KEY, null) ?: prefs.getString("local_reminder_center_v1", "[]") ?: "[]"
        try {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                val due = item.getLong("due")
                val completed = item.optBoolean("completed", false)
                val completedAt = if (item.has("completedAt") && !item.isNull("completedAt")) {
                    // Keep 0L as a legacy-completed marker; dropping it here would
                    // turn an old completed reminder back into an active reminder
                    // after the next save/reload cycle.
                    item.optLong("completedAt")
                } else if (completed) {
                    // Older records had no completion timestamp; preserve them as completed.
                    0L
                } else null
                result.add(
                    Reminder(
                        id = item.getLong("id"),
                        title = item.getString("title"),
                        originalDue = item.optLong("originalDue", due),
                        due = due,
                        completedAt = completedAt
                    )
                )
            }
        } catch (_: Exception) {
            // Keep the screen usable if a legacy/corrupt entry exists.
        }
        return result
    }

    private fun save(prefs: android.content.SharedPreferences, items: List<Reminder>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("originalDue", item.originalDue)
                    .put("due", item.due)
                    .put("completedAt", item.completedAt ?: JSONObject.NULL)
            )
        }
        check(prefs.edit().putString(KEY, array.toString()).commit()) {
            "Reminder history could not be saved securely."
        }
    }

    private fun bucket(item: Reminder, now: Long): String {
        if (item.completed) return "Completed"
        val today = Calendar.getInstance().apply { timeInMillis = now }
        val due = Calendar.getInstance().apply { timeInMillis = item.due }
        if (item.due < now) return "Overdue"
        return if (today.get(Calendar.YEAR) == due.get(Calendar.YEAR) &&
            today.get(Calendar.DAY_OF_YEAR) == due.get(Calendar.DAY_OF_YEAR)
        ) "Today" else "Upcoming"
    }

    fun show(activity: Activity, prefs: android.content.SharedPreferences, onBackToDashboard: () -> Unit) {
        var selected = "All"
        fun render() {
            val all = load(prefs).sortedBy { it.due }
            val now = System.currentTimeMillis()
            val visible = if (selected == "All") all else all.filter { bucket(it, now) == selected }
            val root = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(20, 18, 20, 18)
                setBackgroundColor(Color.rgb(5, 10, 28))
            }
            root.addView(TextView(activity).apply {
                text = "REMINDER CENTER"
                textSize = 20f
                gravity = Gravity.CENTER
                setTextColor(Color.rgb(245, 197, 66))
            })
            root.addView(TextView(activity).apply {
                text = "Encrypted local history • ChatGPT reminders are separate and not auto-synced."
                textSize = 12f
                gravity = Gravity.CENTER
                setTextColor(Color.LTGRAY)
                setPadding(0, 8, 0, 12)
            })
            val filters = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            listOf("All", "Overdue", "Completed", "Today", "Upcoming").forEach { name ->
                filters.addView(Button(activity).apply {
                    text = name
                    isAllCaps = false
                    textSize = 10f
                    setPadding(3, 2, 3, 2)
                    alpha = if (selected == name) 1f else 0.65f
                    setOnClickListener { selected = name; render() }
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            }
            root.addView(filters)

            if (visible.isEmpty()) {
                root.addView(TextView(activity).apply {
                    text = if (all.isEmpty()) "No app reminders saved yet. Add a reminder to start your history."
                    else "No $selected reminders."
                    textSize = 14f
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    setPadding(8, 28, 8, 28)
                })
            }

            visible.forEach { item ->
                val card = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(12, 10, 12, 10)
                    setBackgroundColor(Color.rgb(20, 31, 54))
                }
                card.addView(TextView(activity).apply {
                    text = item.title
                    textSize = 15f
                    setTextColor(Color.rgb(245, 197, 66))
                })
                val dueLabel = if (item.due != item.originalDue) {
                    "Original: ${dateFormat.format(Date(item.originalDue))}\\nNext due: ${dateFormat.format(Date(item.due))}"
                } else "Due: ${dateFormat.format(Date(item.originalDue))}"
                card.addView(TextView(activity).apply {
                    text = "$dueLabel\\nStatus: ${bucket(item, now)}" +
                        (item.completedAt?.takeIf { it > 0L }?.let { "\\nCompleted: ${dateFormat.format(Date(it))}" } ?: "")
                    textSize = 12f
                    setTextColor(Color.LTGRAY)
                    setPadding(0, 4, 0, 4)
                })
                if (!item.completed) {
                    val actions = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                    actions.addView(Button(activity).apply {
                        text = "Complete"
                        isAllCaps = false
                        setOnClickListener {
                            val latest = load(prefs)
                            val index = latest.indexOfFirst { it.id == item.id }
                            if (index >= 0) {
                                latest[index] = latest[index].copy(completedAt = System.currentTimeMillis())
                                save(prefs, latest)
                            }
                            render()
                        }
                    }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    actions.addView(Button(activity).apply {
                        text = "Snooze 1 day"
                        isAllCaps = false
                        setOnClickListener {
                            val latest = load(prefs)
                            val index = latest.indexOfFirst { it.id == item.id }
                            if (index >= 0) {
                                latest[index] = latest[index].copy(due = latest[index].due + 24L * 60L * 60L * 1000L)
                                save(prefs, latest)
                                Toast.makeText(activity, "Snoozed for 1 day. Original due date is retained.", Toast.LENGTH_SHORT).show()
                            }
                            render()
                        }
                    }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    card.addView(actions)
                }
                root.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 8 })
            }

            root.addView(Button(activity).apply {
                text = "+ Add reminder"
                isAllCaps = false
                setOnClickListener { addReminder(activity, prefs) { render() } }
            })
            root.addView(Button(activity).apply {
                text = "Back to dashboard"
                isAllCaps = false
                setOnClickListener { onBackToDashboard() }
            })
            activity.setContentView(ScrollView(activity).apply { addView(root) })
        }
        render()
    }

    private fun addReminder(activity: Activity, prefs: android.content.SharedPreferences, refresh: () -> Unit) {
        val input = EditText(activity).apply {
            hint = "Reminder title"
            setSingleLine(true)
        }
        AlertDialog.Builder(activity)
            .setTitle("New reminder")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Choose date & time") { _, _ ->
                val title = input.text.toString().trim()
                if (title.isBlank()) {
                    Toast.makeText(activity, "Reminder title is required.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val cal = Calendar.getInstance().apply { add(Calendar.MINUTE, 5) }
                DatePickerDialog(activity, { _, year, month, day ->
                    cal.set(Calendar.YEAR, year)
                    cal.set(Calendar.MONTH, month)
                    cal.set(Calendar.DAY_OF_MONTH, day)
                    TimePickerDialog(activity, { _, hour, minute ->
                        cal.set(Calendar.HOUR_OF_DAY, hour)
                        cal.set(Calendar.MINUTE, minute)
                        cal.set(Calendar.SECOND, 0)
                        val due = cal.timeInMillis
                        val all = load(prefs)
                        all.add(Reminder(System.currentTimeMillis(), title, due, due))
                        save(prefs, all)
                        Toast.makeText(activity, "Reminder saved in encrypted local history.", Toast.LENGTH_LONG).show()
                        refresh()
                    }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), false).show()
                }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
            }.show()
    }

    fun showLaunchSummary(activity: Activity, prefs: android.content.SharedPreferences, onReview: () -> Unit) {
        val now = System.currentTimeMillis()
        val overdue = load(prefs).filter { !it.completed && it.due < now }
        if (overdue.isNotEmpty()) {
            AlertDialog.Builder(activity)
                .setTitle("Missed reminders")
                .setMessage("You have ${overdue.size} overdue reminder(s). Their history is preserved.")
                .setNegativeButton("Later", null)
                .setPositiveButton("Review") { _, _ -> onReview() }
                .show()
        }
    }
}
