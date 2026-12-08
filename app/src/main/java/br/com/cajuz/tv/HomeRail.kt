package br.com.cajuz.tv

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*

/** D-pad stays deterministic; accessibility exposes the same logical target and action. */
internal fun Modifier.homeTile(
    title:String, isSelected:Boolean, isLive:Boolean=false,
    activate:(()->Unit)?=null, manage:(()->Unit)?=null
):Modifier = clearAndSetSemantics {
    contentDescription=title
    selected=isSelected
    role=Role.Button
    if(isLive)stateDescription="Ao vivo"
    if(activate!=null)onClick { activate();true }
    if(manage!=null)onLongClick { manage();true }
}
