package org.zwylair.nfldex

import android.util.SparseArray
import android.view.View
import android.widget.LinearLayout
import org.telegram.messenger.MessageObject
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.ChatActivity
import org.telegram.ui.Components.RecyclerListView
import org.telegram.ui.Components.SharedMediaLayout
import org.telegram.ui.Components.SharedMediaLayout.MediaPage
import org.telegram.ui.Components.SharedMediaLayout.SharedMediaData

val SharedMediaLayout.dialogId: Long by field("dialog_id")
val SharedMediaLayout.selectedFiles: Array<SparseArray<MessageObject>> by field()
val SharedMediaLayout.sharedMediaData: Array<SharedMediaData> by field()
val SharedMediaLayout.mediaPages: Array<MediaPage?> by field()
val SharedMediaLayout.actionModeLayout: LinearLayout by field()
val SharedMediaLayout.actionModeViews: ArrayList<View> by field()
val SharedMediaLayout.selectedMessagesCountTextView: View by field()
val SharedMediaLayout.resourcesProvider: Theme.ResourcesProvider? by field()
var SharedMediaLayout.cantDeleteMessagesCount: Int by field()
val SharedMediaLayout.onItemClick by maxArgsMethod("onItemClick")

val MediaPage.listView: RecyclerListView? by field()

var RecyclerListView.onItemLongClickListenerExtended: RecyclerListView.OnItemLongClickListenerExtended? by field()

val ChatActivity.selectedMessagesIds: Array<ChatActivity.SparseArrayWithTouch<MessageObject>> by field()
val ChatActivity.actionsButtonsLayout: Any by field()
val ChatActivity.replyButton: View by field()
val ChatActivity.addToSelectedMessages by maxArgsMethod("addToSelectedMessages")