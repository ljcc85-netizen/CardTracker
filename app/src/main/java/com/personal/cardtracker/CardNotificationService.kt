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

        // 1. 우리카드 (우리WON카드 앱 패키지 등) 또는 텍스트 내 '우리' 포함 승인/결제/취소 알림
        val isWoori = pkg.contains("wooricard") || pkg.contains("wooribank") ||
                (fullContent.contains("우리카드") || (fullContent.contains("우리") &&
                        (fullContent.contains("승인") || fullContent.contains("결제") || fullContent.contains("취소"))))

        // 2. 농협카드 (NH pay / NH올원뱅크 등) 또는 텍스트 내 '농협'/'NH' 포함 알림
        val isNh = pkg.contains("nhcard") || pkg.contains("nhbank") || pkg.contains("nonghyup") ||
                (fullContent.contains("농협") || fullContent.contains("NH카드") ||
                        (fullContent.contains("NH") &&
                                (fullContent.contains("승인") || fullContent.contains("결제") || fullContent.contains("취소"))))

        val cardName = when {
            isWoori -> "우리카드"
            isNh -> "농협카드"
            else -> return
        }

        val isPayment = fullContent.contains("승인") || fullContent.contains("결제") || fullContent.contains("취소")
        if (!isPayment) return

        val matcher = Pattern.compile("([0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)\\s*원").matcher(fullContent)
        if (matcher.find()) {
            val rawAmountStr = matcher.group(1)?.replace(",", "") ?: return
            var amount = rawAmountStr.toLongOrNull() ?: return
            if (amount <= 0) return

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

            sendBroadcast(Intent("com.personal.cardtracker.UPDATED"))
        }
    }
}
