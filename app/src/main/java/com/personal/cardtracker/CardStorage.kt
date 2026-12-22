package com.personal.cardtracker

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

data class Transaction(
    val id: String,
    val cardName: String,
    val amount: Long,
    val rawText: String,
    val timestamp: Long,
    val excluded: Boolean = false
)

object CardStorage {
    private const val PREF_NAME = "card_tracker_prefs"
    private const val KEY_TXS = "transactions"
    private const val KEY_TARGET_SHINHAN = "target_shinhan"
    private const val KEY_TARGET_HYUNDAI = "target_hyundai"

    fun getCurrentMonthKey(): String {
        return SimpleDateFormat("yyyy-MM", Locale.KOREA).format(Date())
    }

    fun getTarget(context: Context, cardName: String): Long {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val key = if (cardName == "신한카드") KEY_TARGET_SHINHAN else KEY_TARGET_HYUNDAI
        return prefs.getLong(key, 300000L) // 기본 목표 실적 30만원
    }

    fun setTarget(context: Context, cardName: String, amount: Long) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val key = if (cardName == "신한카드") KEY_TARGET_SHINHAN else KEY_TARGET_HYUNDAI
        prefs.edit().putLong(key, amount).apply()
    }

    fun addTransaction(context: Context, tx: Transaction) {
        val list = getAllTransactions(context).toMutableList()
        // 3초 이내 동일 내용 중복 알림 방지
        val isDuplicate = list.any {
            it.cardName == tx.cardName && it.amount == tx.amount && Math.abs(it.timestamp - tx.timestamp) < 3000
        }
        if (isDuplicate) return

        list.add(0, tx)
        saveAll(context, list)
    }

    fun toggleExclude(context: Context, id: String) {
        val list = getAllTransactions(context).map {
            if (it.id == id) it.copy(excluded = !it.excluded) else it
        }
        saveAll(context, list)
    }

    fun deleteTransaction(context: Context, id: String) {
        val list = getAllTransactions(context).filter { it.id != id }
        saveAll(context, list)
    }

    fun getThisMonthTransactions(context: Context): List<Transaction> {
        val currentMonth = getCurrentMonthKey()
        val sdf = SimpleDateFormat("yyyy-MM", Locale.KOREA)
        return getAllTransactions(context).filter {
            sdf.format(Date(it.timestamp)) == currentMonth
        }
    }

    fun getAllTransactions(context: Context): List<Transaction> {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val jsonStr = prefs.getString(KEY_TXS, "[]") ?: "[]"
        val arr = JSONArray(jsonStr)
        val result = mutableListOf<Transaction>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            result.add(
                Transaction(
                    id = obj.getString("id"),
                    cardName = obj.getString("cardName"),
                    amount = obj.getLong("amount"),
                    rawText = obj.getString("rawText"),
                    timestamp = obj.getLong("timestamp"),
                    excluded = obj.optBoolean("excluded", false)
                )
            )
        }
        return result
    }

    private fun saveAll(context: Context, list: List<Transaction>) {
        val arr = JSONArray()
        for (tx in list) {
            val obj = JSONObject().apply {
                put("id", tx.id)
                put("cardName", tx.cardName)
                put("amount", tx.amount)
                put("rawText", tx.rawText)
                put("timestamp", tx.timestamp)
                put("excluded", tx.excluded)
            }
            arr.put(obj)
        }
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_TXS, arr.toString()).apply()
    }
}
