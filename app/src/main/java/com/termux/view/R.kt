package com.termux.view

import android.content.Context
import android.util.TypedValue

/** D8 strips AAR resources. Resolve the five selection handles/menu IDs against the host. */
object R {
    object string {
        const val copy_text = android.R.string.copy
        const val paste_text = android.R.string.paste
        @JvmField val text_selection_more = heizige.kk.khatkit.app.R.string.more_options
    }

    object drawable {
        @JvmField var text_select_handle_left_material = 0
        @JvmField var text_select_handle_right_material = 0

        fun bind(context: Context) {
            fun handle(attr: Int): Int {
                val out = TypedValue()
                context.theme.resolveAttribute(attr, out, true)
                return out.resourceId
            }
            text_select_handle_left_material = handle(android.R.attr.textSelectHandleLeft)
            text_select_handle_right_material = handle(android.R.attr.textSelectHandleRight)
        }
    }
}
