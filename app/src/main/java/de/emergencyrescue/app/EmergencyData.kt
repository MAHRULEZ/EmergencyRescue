package de.emergencyrescue.app

import org.json.JSONArray
import org.json.JSONObject

data class EmergencyContact(
    val name: String = "",
    val relation: String = "",
    val phone: String = "",
)

data class EmergencyData(
    val name: String = "",
    val birthDate: String = "",
    val bloodType: String = "",
    val insurer: String = "",
    val insuranceNumber: String = "",
    val allergies: String = "",
    val medications: String = "",
    val conditions: String = "",
    val organDonor: String = "",
    val notes: String = "",
    val contacts: List<EmergencyContact> = emptyList(),
) {
    val isEmpty: Boolean
        get() = listOf(
            name, birthDate, bloodType, insurer, insuranceNumber,
            allergies, medications, conditions, organDonor, notes,
        ).all { it.isBlank() } && contacts.none { it.phone.isNotBlank() }

    /** Kurzfassung für die Sperrbildschirm-Benachrichtigung. */
    fun summary(): String = buildList {
        if (name.isNotBlank()) add(name)
        if (bloodType.isNotBlank()) add("Blutgruppe $bloodType")
        if (allergies.isNotBlank()) add("Allergien: $allergies")
        if (conditions.isNotBlank()) add("Vorerkrankungen: $conditions")
        if (medications.isNotBlank()) add("Medikamente: $medications")
        if (insurer.isNotBlank() || insuranceNumber.isNotBlank())
            add("KV: ${listOf(insurer, insuranceNumber).filter { it.isNotBlank() }.joinToString(" ")}")
        contacts.firstOrNull { it.phone.isNotBlank() }?.let {
            add("Notfallkontakt: ${it.name} ${it.phone}".trim())
        }
    }.joinToString("\n")

    fun toJson(): String = JSONObject().apply {
        put("name", name)
        put("birthDate", birthDate)
        put("bloodType", bloodType)
        put("insurer", insurer)
        put("insuranceNumber", insuranceNumber)
        put("allergies", allergies)
        put("medications", medications)
        put("conditions", conditions)
        put("organDonor", organDonor)
        put("notes", notes)
        put("contacts", JSONArray().apply {
            contacts.forEach {
                put(JSONObject().put("name", it.name).put("relation", it.relation).put("phone", it.phone))
            }
        })
    }.toString()

    companion object {
        fun fromJson(json: String?): EmergencyData {
            if (json.isNullOrBlank()) return EmergencyData()
            return try {
                val o = JSONObject(json)
                val arr = o.optJSONArray("contacts") ?: JSONArray()
                EmergencyData(
                    name = o.optString("name"),
                    birthDate = o.optString("birthDate"),
                    bloodType = o.optString("bloodType"),
                    insurer = o.optString("insurer"),
                    insuranceNumber = o.optString("insuranceNumber"),
                    allergies = o.optString("allergies"),
                    medications = o.optString("medications"),
                    conditions = o.optString("conditions"),
                    organDonor = o.optString("organDonor"),
                    notes = o.optString("notes"),
                    contacts = (0 until arr.length()).map { i ->
                        val c = arr.getJSONObject(i)
                        EmergencyContact(c.optString("name"), c.optString("relation"), c.optString("phone"))
                    },
                )
            } catch (e: Exception) {
                EmergencyData()
            }
        }
    }
}
