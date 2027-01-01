# R8 9.3.16 merged this facade into MenuLensKt and reused the menu height (float)
# register for a boolean branch. ART on Android 13 rejects the entire menu class.
-keep,allowshrinking class ui.feice.mochi.basic.menu.DropdownOverlayKt {
    static void MochiOverlay-*(...);
}
-keep class heizige.kk.khatkit.terminal.api.** { *; }
-keep class * implements heizige.kk.khatkit.terminal.api.TerminalEvents { *; }
-keep class com.termux.view.R$* { *; }
-keep class kotlin.jvm.internal.Intrinsics { *; }
