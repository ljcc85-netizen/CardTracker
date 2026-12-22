package com.personal.cardtracker

import android.app.AlertDialog
import android.content.*
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity() {

    private lateinit var rootLayout: LinearLayout
    private val numFormat = NumberFormat.getNumberInstance(Locale.KOREA)

    private val updateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            renderUI()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val scrollView = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F4F6F9"))
        }
        rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 40, 40, 60)
        }
        scrollView.addView(rootLayout)
        setContentView(scrollView)
    }

    override fun onResume() {
        super.onResume()
        val filter = IntentFilter("com.personal.cardtracker.UPDATED")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(updateReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(updateReceiver, filter)
        }
        renderUI()
    }

    override fun onPause() {
        super.onPause()
        unregisterReceiver(updateReceiver)
    }

    private fun isNotificationPermissionGranted(): Boolean {
        return NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
    }

    private fun renderUI() {
        rootLayout.removeAllViews()

        // 1. 알림 권한 상태 배너
        if (!isNotificationPermissionGranted()) {
            val warnBtn = Button(this).apply {
                text = "⚠️ 알림 접근 권한 허용하기 (필수)"
                setBackgroundColor(Color.parseColor("#FF5252"))
                setTextColor(Color.WHITE)
                setOnClickListener {
                    startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
            }
            rootLayout.addView(warnBtn)
        }

        // 2. 상단 월 표시 및 수동 추가 버튼
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 20, 0, 20)
        }
        val monthTitle = TextView(this).apply {
            text = "${CardStorage.getCurrentMonthKey()} 실적 현황"
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E293B"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val addManualBtn = Button(this).apply {
            text = "+ 수동 입력"
            textSize = 12f
            setOnClickListener { showManualAddDialog() }
        }
        headerRow.addView(monthTitle)
        headerRow.addView(addManualBtn)
        rootLayout.addView(headerRow)

        val monthTxs = CardStorage.getThisMonthTransactions(this)

        // 3. 신한카드 & 현대카드 실적 카드 박스
        rootLayout.addView(createCardSummaryBox("신한카드", "#0046FF", monthTxs))
        rootLayout.addView(createCardSummaryBox("현대카드", "#111111", monthTxs))

        // 4. 이번 달 결제 내역 리스트
        val listHeader = TextView(this).apply {
            text = "이번 달 자동 집계 내역 (터치 시 실적 제외/포함)"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#475569"))
            setPadding(0, 36, 0, 16)
        }
        rootLayout.addView(listHeader)

        if (monthTxs.isEmpty()) {
            val emptyText = TextView(this).apply {
                text = "아직 집계된 결제 알림이 없습니다.\n신한·현대카드 앱 알림이 오면 자동으로 기록됩니다."
                setTextColor(Color.GRAY)
                setPadding(20, 40, 20, 40)
                gravity = Gravity.CENTER
            }
            rootLayout.addView(emptyText)
        } else {
            val sdf = SimpleDateFormat("MM/dd HH:mm", Locale.KOREA)
            for (tx in monthTxs) {
                val itemBox = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setBackgroundColor(if (tx.excluded) Color.parseColor("#E2E8F0") else Color.WHITE)
                    setPadding(32, 24, 32, 24)
                    val params = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    params.setMargins(0, 0, 0, 16)
                    layoutParams = params

                    setOnClickListener {
                        CardStorage.toggleExclude(this@MainActivity, tx.id)
                        renderUI()
                    }
                    setOnLongClickListener {
                        AlertDialog.Builder(this@MainActivity)
                            .setTitle("내역 삭제")
                            .setMessage("이 내역을 완전히 삭제할까요?")
                            .setPositiveButton("삭제") { _, _ ->
                                CardStorage.deleteTransaction(this@MainActivity, tx.id)
                                renderUI()
                            }
                            .setNegativeButton("취소", null)
                            .show()
                        true
                    }
                }

                val topLine = TextView(this).apply {
                    val statusTag = if (tx.excluded) " [실적제외]" else ""
                    text = "[${tx.cardName}] ${numFormat.format(tx.amount)}원$statusTag"
                    textSize = 16f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(
                        when {
                            tx.excluded -> Color.GRAY
                            tx.amount < 0 -> Color.RED
                            else -> Color.parseColor("#0F172A")
                        }
                    )
                }

                val subLine = TextView(this).apply {
                    text = "${sdf.format(Date(tx.timestamp))} · ${tx.rawText}"
                    textSize = 12f
                    setTextColor(Color.parseColor("#64748B"))
                    setPadding(0, 8, 0, 0)
                }

                itemBox.addView(topLine)
                itemBox.addView(subLine)
                rootLayout.addView(itemBox)
            }
        }
    }

    private fun createCardSummaryBox(cardName: String, colorHex: String, allMonthTxs: List<Transaction>): LinearLayout {
        val target = CardStorage.getTarget(this, cardName)
        val currentSum = allMonthTxs
            .filter { it.cardName == cardName && !it.excluded }
            .sumOf { it.amount }
        val remaining = (target - currentSum).coerceAtLeast(0L)
        val percent = if (target > 0) ((currentSum.toDouble() / target) * 100).toInt().coerceIn(0, 100) else 100

        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            setPadding(36, 32, 36, 32)
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            params.setMargins(0, 0, 0, 24)
            layoutParams = params

            val titleRow = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val nameTv = TextView(this@MainActivity).apply {
                text = cardName
                textSize = 18f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(colorHex))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val editTargetTv = TextView(this@MainActivity).apply {
                text = "목표: ${numFormat.format(target)}원 (수정)"
                textSize = 12f
                setTextColor(Color.parseColor("#64748B"))
                setOnClickListener { showTargetEditDialog(cardName, target) }
            }
            titleRow.addView(nameTv)
            titleRow.addView(editTargetTv)

            val amountTv = TextView(this@MainActivity).apply {
                text = "누적 ${numFormat.format(currentSum)}원 ($percent%)"
                textSize = 22f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#1E293B"))
                setPadding(0, 16, 0, 12)
            }

            val progressBar = ProgressBar(this@MainActivity, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100
                progress = percent
            }

            val remainTv = TextView(this@MainActivity).apply {
                text = if (remaining == 0L) "🎉 이번 달 목표 실적을 달성했습니다!" else "목표까지 ${numFormat.format(remaining)}원 남음"
                textSize = 13f
                setTextColor(if (remaining == 0L) Color.parseColor("#16A34A") else Color.parseColor("#475569"))
                setPadding(0, 12, 0, 0)
            }

            addView(titleRow)
            addView(amountTv)
            addView(progressBar)
            addView(remainTv)
        }
    }

    private fun showTargetEditDialog(cardName: String, currentTarget: Long) {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(currentTarget.toString())
        }
        AlertDialog.Builder(this)
            .setTitle("$cardName 월 목표 실적 설정")
            .setView(input)
            .setPositiveButton("저장") { _, _ ->
                val newVal = input.text.toString().toLongOrNull() ?: return@setPositiveButton
                CardStorage.setTarget(this, cardName, newVal)
                renderUI()
            }
            .setNegativeButton("취소", null)
            .show()
    }

    private fun showManualAddDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 12)
        }
        val spinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, arrayOf("신한카드", "현대카드"))
        }
        val amountInput = EditText(this).apply {
            hint = "결제 금액 (예: 15000)"
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        val memoInput = EditText(this).apply {
            hint = "사용처 메모 (예: 스타벅스)"
        }
        layout.addView(spinner)
        layout.addView(amountInput)
        layout.addView(memoInput)

        AlertDialog.Builder(this)
            .setTitle("결제 내역 수동 추가")
            .setView(layout)
            .setPositiveButton("추가") { _, _ ->
                val amount = amountInput.text.toString().toLongOrNull() ?: return@setPositiveButton
                val card = spinner.selectedItem.toString()
                val memo = memoInput.text.toString().ifBlank { "수동 입력" }
                CardStorage.addTransaction(
                    this,
                    Transaction(
                        id = UUID.randomUUID().toString(),
                        cardName = card,
                        amount = amount,
                        rawText = memo,
                        timestamp = System.currentTimeMillis()
                    )
                )
                renderUI()
            }
            .setNegativeButton("취소", null)
            .show()
    }
}
