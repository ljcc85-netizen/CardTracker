package com.personal.cardtracker

import android.app.Notification
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.UUID
import java.util.regex.Pattern

class CardNotificationService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val pkg = sbn.packageName ?: return
        val extras = sbn.notification?.extras ?: return

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString() ?: text
        val fullContent = "$title $bigText".trim()

        if (fullContent.isBlank()) return

        // 1. 신한카드 (신한 SOL페이 / 신한카드 앱 패키지) 또는 텍스트 내 '신한' 포함 승인 알림
        val isShinhan = pkg.contains("shcard") || pkg.contains("shinhan") ||
                (fullContent.contains("신한") && (fullContent.contains("승인") || fullContent.contains("결제")))

        // 2. 현대카드 (현대카드 앱 패키지) 또는 텍스트 내 '현대' 포함 승인 알림
        val isHyundai = pkg.contains("hyundaicard") ||
                (fullContent.contains("현대") && (fullContent.contains("승인") || fullContent.contains("결제")))

        val cardName = when {
            isShinhan -> "신한카드"
            isHyundai -> "현대카드"
            else -> return
        }

        // 결제/승인/취소 키워드 확인 (광고성 푸시 제외)
        val isPayment = fullContent.contains("승인") || fullContent.contains("결제") || fullContent.contains("취소")
        if (!isPayment) return

        // 금액 추출 (예: "15,400원" -> 15400)
        val matcher = Pattern.compile("([0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)\\s*원").matcher(fullContent)
        if (matcher.find()) {
            val rawAmountStr = matcher.group(1)?.replace(",", "") ?: return
            var amount = rawAmountStr.toLongOrNull() ?: return
            if (amount <= 0) return

            // 취소 알림일 경우 마이너스(-) 처리하여 누적 실적에서 자동 차감
            if (fullContent.contains("취소")) {
                amount = -amount
            }

            val tx = Transaction(
                id = UUID.randomUUID().toString(),
                cardName = cardName,
                amount = amount,
                rawText = fullContent.replace("\n", " "),
                timestamp = System.currentTimeMillis()
            )
            CardStorage.addTransaction(applicationContext, tx)

            // 화면 갱신 브로드캐스트 전송
            sendBroadcast(Intent("com.personal.cardtracker.UPDATED"))
        }
    }
}
