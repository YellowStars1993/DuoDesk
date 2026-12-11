// TwinDesk — Copyright (C) 2026 inukaasith. GPL-3.0, see LICENSE.
// Every notification TwinDesk posts: the link (the foreground service), invites, files arriving,
// files copied on the computer (Copy / Save), and the computer's own notifications.
package com.twindesk.android

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import android.content.Intent
import android.net.Uri

object Notify {
    const val CH_LINK = "link"
    const val CH_INVITE = "invite"
    const val CH_FILES = "files"
    const val CH_CLIP = "clip"
    const val CH_COMPUTER = "computer"
    const val CH_UPDATES = "updates"
    const val CH_SCREEN = "screen"
    const val CH_ASK = "ask"
    const val CH_REZUME = "rezume.now" // what's in use on the computer: shown with the others, no sound ("rezume", silent, hid it)
    const val CH_REZUME_SENT = "rezume.sent" // … sent on purpose (Send to), rings

    const val ID_LINK = 1
    const val ID_INVITE = 2
    const val ID_FCLIP = 3
    const val ID_ADB = 4
    const val ID_PAIR = 5
    const val ID_UPDATE = 6
    const val ID_SCREEN = 7
    const val ID_HOTSPOT = 8
    const val ID_WIFI = 9
    const val ID_INPUT = 10
    const val ID_HUB_ASK = 11
    const val ID_REZUME = 13 // ReZume: the computer's tab or document (the last one only)
    const val ID_REZUME_READY = 14 // … a document that came, to open
    const val ID_SOUND = 12 // the sound capture: asking for Start, then its service's own
    private const val ID_FILES_BASE = 1000
    private const val ID_COMPUTER_BASE = 100000

    private fun nm(ctx: Context) = ctx.getSystemService(NotificationManager::class.java)

    // Every notification in DuoDesk's violet (the small icon's tint and the action buttons).
    private fun nb(ctx: Context, ch: String) = Notification.Builder(ctx, ch).setColor(0xFF8A5CFF.toInt())

    fun channels(ctx: Context) {
        val n = nm(ctx)
        n.createNotificationChannel(NotificationChannel(CH_LINK, localizedText(ctx, "Connection"), NotificationManager.IMPORTANCE_LOW).apply {
            description = localizedText(ctx, "Shown while DuoDesk is ready for your computer")
            setShowBadge(false)
        })
        n.createNotificationChannel(NotificationChannel(CH_INVITE, localizedText(ctx, "Pairing requests"), NotificationManager.IMPORTANCE_HIGH))
        n.createNotificationChannel(NotificationChannel(CH_FILES, localizedText(ctx, "Files"), NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = localizedText(ctx, "Files arriving from your computer")
        })
        n.createNotificationChannel(NotificationChannel(CH_CLIP, localizedText(ctx, "Copied on your computer"), NotificationManager.IMPORTANCE_HIGH).apply {
            description = localizedText(ctx, "Files copied with the shortcut, ready to copy or save here")
        })
        n.createNotificationChannel(NotificationChannel(CH_COMPUTER, localizedText(ctx, "Your computer’s notifications"), NotificationManager.IMPORTANCE_HIGH))
        n.createNotificationChannel(NotificationChannel(CH_SCREEN, localizedText(ctx, "Shared screens"), NotificationManager.IMPORTANCE_HIGH).apply {
            description = localizedText(ctx, "Your computer started sharing its screen with this phone")
        })
        n.createNotificationChannel(NotificationChannel(CH_UPDATES, localizedText(ctx, "Updates"), NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = localizedText(ctx, "A new version of DuoDesk on GitHub")
        })
    }

    fun openApp(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun action(ctx: Context, action: String, req: Int, extra: String = ""): PendingIntent = PendingIntent.getBroadcast(
        ctx, req, Intent(ctx, ActionReceiver::class.java).setAction(action).putExtra("arg", extra),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    // The computer started sharing and the viewer couldn't open by itself (no "Display over other
    // apps"): tap to see it.
    fun screen(ctx: Context, name: String) {
        val open = PendingIntent.getActivity(
            ctx, 7, Intent(ctx, ViewerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        runCatching {
            nm(ctx).notify(ID_SCREEN, nb(ctx, CH_SCREEN)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(localizedText(ctx, "{arg0} is sharing its screen", name))
                .setContentText(localizedText(ctx, "Tap to see it here"))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build())
        }
    }

    fun cancelScreen(ctx: Context) = runCatching { nm(ctx).cancel(ID_SCREEN) }.let { }

    fun link(ctx: Context, core: Core): Notification {
        val h = core.host
        val b = nb(ctx, CH_LINK)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentIntent(openApp(ctx))
            .setOngoing(true)
            .setShowWhen(false)
        when {
            h != null -> {
                b.setContentTitle(localizedText(ctx, "Connected to {arg0}", h.name))
                b.setContentText(core.files.activeLine() ?: localizedText(ctx, "Files, clipboard and notifications are shared"))
                // Three buttons at most: wireless debugging being off has its own notification (adbOff).
                b.addAction(Notification.Action.Builder(null, localizedText(ctx, "Send clipboard"), action(ctx, ActionReceiver.SEND_CLIP, 11)).build())
                b.addAction(Notification.Action.Builder(null, localizedText(ctx, "Disconnect"), action(ctx, ActionReceiver.DISCONNECT, 12)).build())
            }
            core.link.state == "connecting" -> b.setContentTitle(localizedText(ctx, "Connecting to {arg0}…", core.link.host?.name ?: localizedText(ctx, "your computer")))
            else -> {
                b.setContentTitle(localizedText(ctx, "Ready for your computer"))
                val near = core.hosts().firstOrNull { core.isNear(it.id) }
                b.setContentText(if (near != null) localizedText(ctx, "{arg0} is nearby", near.name) else localizedText(ctx, "Open DuoDesk on your computer to connect"))
                if (near != null) b.addAction(Notification.Action.Builder(null, localizedText(ctx, "Connect to {arg0}", near.name), action(ctx, ActionReceiver.CONNECT, 13, near.id)).build())
            }
        }
        b.addAction(Notification.Action.Builder(null, localizedText(ctx, "Exit"), action(ctx, ActionReceiver.EXIT, 15)).build())
        return b.build()
    }

    fun invite(ctx: Context, name: String) {
        nm(ctx).notify(
            ID_INVITE,
            nb(ctx, CH_INVITE)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(localizedText(ctx, "{arg0} wants to pair", name))
                .setContentText(localizedText(ctx, "Open DuoDesk to compare the code"))
                .setContentIntent(openApp(ctx))
                .setAutoCancel(true)
                .build(),
        )
    }

    fun cancelInvite(ctx: Context) = nm(ctx).cancel(ID_INVITE)

    // The computer (a Mac, through Bluetooth) wants this phone's screen, which needs Wi-Fi: the
    // hotspot, which only the person can switch on. Tap: the hotspot settings.
    fun hotspot(ctx: Context, name: String) {
        val settings = Intent("android.settings.TETHER_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val target = if (settings.resolveActivity(ctx.packageManager) != null) settings
            else Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val open = PendingIntent.getActivity(ctx, 8, target, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        runCatching {
            nm(ctx).notify(ID_HOTSPOT, nb(ctx, CH_INVITE)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(localizedText(ctx, "Switch on the hotspot for {arg0}", name))
                .setContentText(localizedText(ctx, "{arg0} isn’t on this phone’s network. Tap to open the hotspot, then type its name and password on {arg0}.", name))
                .setStyle(Notification.BigTextStyle().bigText(localizedText(ctx, "{arg0} isn’t on this phone’s network. Tap to open the hotspot, then type its name and password on {arg0}.", name)))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build())
        }
    }

    fun cancelHotspot(ctx: Context) = nm(ctx).cancel(ID_HOTSPOT)

    // Wi-Fi Direct needs Wi-Fi on (no network needed), and Android doesn't let apps switch it on.
    fun wifiOff(ctx: Context, name: String) {
        val panel = Intent(if (Build.VERSION.SDK_INT >= 29) android.provider.Settings.Panel.ACTION_WIFI else android.provider.Settings.ACTION_WIFI_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val open = PendingIntent.getActivity(ctx, 9, panel, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val text = localizedText(ctx, "Files and screens with {arg0} go over a direct Wi-Fi link. Tap to switch Wi-Fi on; it doesn’t need to join a network.", name)
        runCatching {
            nm(ctx).notify(ID_WIFI, nb(ctx, CH_INVITE)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(localizedText(ctx, "Switch on Wi-Fi for {arg0}", name))
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build())
        }
        // TwinDesk on screen: the Wi-Fi panel straight away (Android ignores this from the background).
        runCatching { ctx.startActivity(panel) }
    }

    fun cancelWifiOff(ctx: Context) = nm(ctx).cancel(ID_WIFI)

    // The computer's mouse wants this phone without wireless debugging: the Accessibility switch.
    // supported: this build has the Accessibility service (the full one); else the app, which says how to get it.
    fun input(ctx: Context, name: String, supported: Boolean) {
        val to = if (supported) Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS) else Intent(ctx, MainActivity::class.java)
        val open = PendingIntent.getActivity(ctx, 10, to.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val text = if (supported) localizedText(ctx, "To use {arg0}’s mouse and keyboard here without wireless debugging, switch on DuoDesk in Accessibility (Installed apps). Tap to open it.", name)
            else localizedText(ctx, "This build of DuoDesk can’t take {arg0}’s mouse and keyboard without wireless debugging. Set up wireless debugging, then {arg0} installs DuoDesk with notifications, which can (its Phone page › Install).", name)
        runCatching {
            nm(ctx).notify(ID_INPUT, nb(ctx, CH_INVITE)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(localizedText(ctx, "Let {arg0} control this phone", name))
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build())
        }
    }

    fun cancelInput(ctx: Context) = nm(ctx).cancel(ID_INPUT)

    // The computer wants this phone's sound and adb can't carry it (Sound.kt): Start asks for the capture.
    fun sound(ctx: Context, name: String) {
        val start = PendingIntent.getActivity(ctx, 12, Intent(ctx, SoundActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val text = localizedText(ctx, "Without wireless debugging, DuoDesk captures it: Start, then Android asks once more. Apps that don’t allow it stay silent.")
        runCatching {
            nm(ctx).notify(ID_SOUND, nb(ctx, CH_INVITE)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(localizedText(ctx, "Play this phone’s sound on {arg0}", name))
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setContentIntent(start)
                .addAction(Notification.Action.Builder(null, localizedText(ctx, "Start"), start).build())
                .setOnlyAlertOnce(true)
                .build())
        }
    }

    fun cancelSound(ctx: Context) = runCatching { nm(ctx).cancel(ID_SOUND) }.let { }

    // While it plays there (SoundService's own notification): Stop ends it.
    fun soundOn(ctx: Context, name: String): Notification = nb(ctx, CH_LINK)
        .setSmallIcon(R.drawable.ic_stat)
        .setContentTitle(localizedText(ctx, "This phone’s sound plays on {arg0}", name))
        .setContentIntent(openApp(ctx))
        .setOngoing(true)
        .addAction(Notification.Action.Builder(null, localizedText(ctx, "Stop"), action(ctx, ActionReceiver.SOUND_STOP, 13)).build())
        .build()

    // The computer's Allow for Calls, Messages or Photos, when the prompt can't open by itself
    // (no "Display over other apps"): tap for Android's prompt. Its channel is made the first time.
    fun hubAsk(ctx: Context, what: String, name: String) {
        val open = PendingIntent.getActivity(ctx, 11, Intent(ctx, PermActivity::class.java).putExtra("what", what).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val text = localizedText(ctx, "{arg0} asks to use {arg1} from this phone. Tap to allow it.", name, localizedText(ctx, Hub.label(what)))
        runCatching {
            nm(ctx).createNotificationChannel(NotificationChannel(CH_ASK, localizedText(ctx, "Requests from your computer"), NotificationManager.IMPORTANCE_HIGH).apply {
                description = localizedText(ctx, "Your computer asks for access it needs (Calls, Messages, Photos)")
            })
            nm(ctx).notify(ID_HUB_ASK, nb(ctx, CH_ASK)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(localizedText(ctx, "Allow {arg0} for {arg1}", localizedText(ctx, Hub.label(what)), name))
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build())
        }
    }

    fun cancelHubAsk(ctx: Context) = runCatching { nm(ctx).cancel(ID_HUB_ASK) }.let { }

    // A new release on GitHub (Updates): tap to download it in the browser.
    fun update(ctx: Context, latest: String, current: String) {
        val open = PendingIntent.getActivity(
            ctx, 50, Intent(Intent.ACTION_VIEW, Uri.parse(Core.get(ctx).updates.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        nm(ctx).notify(
            ID_UPDATE,
            nb(ctx, CH_UPDATES)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(localizedText(ctx, "DuoDesk {arg0} is available", latest))
                .setContentText(localizedText(ctx, "You have {arg0}. Tap to download the new version.", current))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
    }

    // Wireless debugging went off while connected (MIUI / HyperOS do that): tap to turn it on.
    fun adbOff(ctx: Context, computer: String) {
        val open = PendingIntent.getActivity(
            ctx, 30, Intent(ctx, AdbActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        nm(ctx).notify(
            ID_ADB,
            nb(ctx, CH_INVITE)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(localizedText(ctx, "Wireless debugging is off"))
                .setContentText(localizedText(ctx, "{arg0} needs it for this screen, its mouse and keyboard here, and sound. Tap, then turn on USB debugging and Wireless debugging (both).", computer))
                .setStyle(Notification.BigTextStyle().bigText(localizedText(ctx, "{arg0} needs it for this screen, its mouse and keyboard here, and sound. Tap, then turn on USB debugging and Wireless debugging (both).", computer)))
                .setContentIntent(open)
                .setOnlyAlertOnce(true)
                .setAutoCancel(true)
                .build(),
        )
    }

    fun cancelAdbOff(ctx: Context) = nm(ctx).cancel(ID_ADB)

    // The pairing code box: type the code from "Pair device with pairing code" right here, so
    // Settings' dialog stays open (it closes when you switch apps).
    fun pairCode(ctx: Context, computer: String) {
        val input = android.app.RemoteInput.Builder("code").setLabel("6-digit pairing code").build()
        val pi = PendingIntent.getBroadcast(
            ctx, 40, Intent(ctx, ActionReceiver::class.java).setAction(ActionReceiver.PAIR_CODE),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        nm(ctx).notify(
            ID_PAIR,
            nb(ctx, CH_INVITE)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(localizedText(ctx, "Type the pairing code here"))
                .setContentText(localizedText(ctx, "Settings shows a 6-digit code. Type it here to pair with {arg0}.", computer))
                .setStyle(Notification.BigTextStyle().bigText(localizedText(ctx, "Settings shows a 6-digit code under “Pair with device”. Tap Enter code, type it, and send. {arg0} does the rest.", computer)))
                .setOnlyAlertOnce(false)
                .addAction(Notification.Action.Builder(null, localizedText(ctx, "Enter code"), pi).addRemoteInput(input).build())
                .build(),
        )
    }

    fun pairResult(ctx: Context, title: String, text: String, again: Boolean, progress: Boolean = false) {
        val b = nb(ctx, CH_INVITE)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setAutoCancel(!progress)
        if (progress) b.setProgress(0, 0, true).setOngoing(true)
        if (again) {
            val input = android.app.RemoteInput.Builder("code").setLabel("6-digit pairing code").build()
            val pi = PendingIntent.getBroadcast(
                ctx, 40, Intent(ctx, ActionReceiver::class.java).setAction(ActionReceiver.PAIR_CODE),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            b.addAction(Notification.Action.Builder(null, localizedText(ctx, "Enter code"), pi).addRemoteInput(input).build())
        }
        nm(ctx).notify(ID_PAIR, b.build())
    }

    // Files on their way (progress) and when they are here (open / show).
    // up: going to the computer (the upload arrow).
    fun files(ctx: Context, key: Int, title: String, text: String, progress: Int?, open: Intent?, up: Boolean = false) {
        val b = nb(ctx, CH_FILES)
            .setSmallIcon(if (up) (if (progress != null) android.R.drawable.stat_sys_upload else android.R.drawable.stat_sys_upload_done)
                else if (progress != null) android.R.drawable.stat_sys_download else android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setOngoing(progress != null)
            .setAutoCancel(progress == null)
        if (progress != null) b.setProgress(100, progress, progress < 0)
        if (open != null) b.setContentIntent(PendingIntent.getActivity(ctx, key, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        nm(ctx).notify(ID_FILES_BASE + key, b.build())
    }

    fun cancelFiles(ctx: Context, key: Int) = nm(ctx).cancel(ID_FILES_BASE + key)

    // The computer copied files with its shortcut: copy them here, or save them.
    fun fclipOffer(ctx: Context, from: String, what: String, id: String) {
        nm(ctx).notify(
            ID_FCLIP,
            nb(ctx, CH_CLIP)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(localizedText(ctx, "Copied on {arg0}", from))
                .setContentText(what)
                .setContentIntent(openApp(ctx))
                .setTimeoutAfter(10 * 60 * 1000L)
                .addAction(Notification.Action.Builder(null, localizedText(ctx, "Copy to clipboard"), action(ctx, ActionReceiver.FCLIP_COPY, 21, id)).build())
                .addAction(Notification.Action.Builder(null, localizedText(ctx, "Save to Downloads"), action(ctx, ActionReceiver.FCLIP_SAVE, 22, id)).build())
                .build(),
        )
    }

    // Files are on the clipboard: paste them anywhere, or share them.
    fun fclipReady(ctx: Context, title: String, text: String, share: Intent?) {
        val b = nb(ctx, CH_CLIP)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setTimeoutAfter(5 * 60 * 1000L)
            .setAutoCancel(true)
        if (share != null) {
            val pi = PendingIntent.getActivity(ctx, 23, Intent.createChooser(share, localizedText(ctx, "Share")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            b.addAction(Notification.Action.Builder(null, "Share…", pi).build())
            b.setContentIntent(pi)
        }
        nm(ctx).notify(ID_FCLIP, b.build())
    }

    fun fclipProgress(ctx: Context, title: String, progress: Int) {
        nm(ctx).notify(
            ID_FCLIP,
            nb(ctx, CH_CLIP)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .setProgress(100, progress, progress < 0)
                .build(),
        )
    }

    fun cancelFclip(ctx: Context) = nm(ctx).cancel(ID_FCLIP)

    // icon: the app's (from the computer), else TwinDesk's own shows.
    fun fromComputer(ctx: Context, key: String, app: String, title: String, body: String, computer: String, icon: android.graphics.Bitmap? = null) {
        nm(ctx).notify(
            ID_COMPUTER_BASE + (key.hashCode() and 0xffff),
            nb(ctx, CH_COMPUTER)
                .setSmallIcon(R.drawable.ic_stat)
                .setLargeIcon(icon)
                .setSubText("$app · $computer")
                .setContentTitle(title.ifEmpty { app })
                .setContentText(body)
                .setStyle(Notification.BigTextStyle().bigText(body))
                .setAutoCancel(true)
                .build(),
        )
    }

    // ReZume (Rezume.kt): the computer's tab or document, to go on with here. Constant (like Handoff's
    // icon, it stays while the computer offers it), quiet, replaced by the next, gone when the computer
    // offers nothing; Open and Dismiss. loud: sent on purpose (Send to on the computer). Its channel is made the first time.
    fun rezume(ctx: Context, computer: String, o: Rezume.Offer, loud: Boolean) {
        val n = nm(ctx)
        if (n.getNotificationChannel(CH_REZUME) == null) {
            runCatching { n.deleteNotificationChannel("rezume") } // the first one, silent: it went under the computer's notifications
            n.createNotificationChannel(NotificationChannel(CH_REZUME, "ReZume", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = localizedText(ctx, "What you were doing on your computer, to go on with here")
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            })
        }
        if (loud && n.getNotificationChannel(CH_REZUME_SENT) == null) n.createNotificationChannel(NotificationChannel(CH_REZUME_SENT, localizedText(ctx, "ReZume: sent to this phone"), NotificationManager.IMPORTANCE_HIGH).apply {
            description = localizedText(ctx, "A page or document sent here from your computer")
        })
        val tap = PendingIntent.getActivity(ctx, ID_REZUME, Intent(ctx, RezumeActivity::class.java).putExtra("id", o.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val what = if (o.kind == "web") (Uri.parse(o.url).host ?: o.url) else o.name
        n.notify(ID_REZUME, nb(ctx, if (loud) CH_REZUME_SENT else CH_REZUME)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(localizedText(ctx, "Continue from {arg0}", computer))
            .setContentText(o.title + if (what != o.title) " · $what" else "")
            .setSubText(o.appName.ifEmpty { null })
            .setContentIntent(tap)
            .setOngoing(true)
            .setAutoCancel(false)
            .setGroup("rezume") // its own card, never bundled with the computer's notifications
            .setOnlyAlertOnce(!loud)
            .addAction(Notification.Action.Builder(null, localizedText(ctx, "Open"), tap).build())
            .addAction(Notification.Action.Builder(null, localizedText(ctx, "Dismiss"), action(ctx, ActionReceiver.REZUME_DISMISS, ID_REZUME)).build())
            .build())
    }

    fun cancelRezume(ctx: Context) = runCatching { nm(ctx).cancel(ID_REZUME) }.let { }

    fun rezumeReady(ctx: Context, name: String, view: Intent) {
        nm(ctx).notify(ID_REZUME_READY, nb(ctx, CH_FILES)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(name)
            .setContentText(localizedText(ctx, "From your computer. Tap to open."))
            .setContentIntent(PendingIntent.getActivity(ctx, ID_REZUME_READY, view, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .setAutoCancel(true)
            .build())
    }

    fun viewIntent(uri: Uri, mime: String?): Intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime ?: "*/*")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
}
