package br.com.cajuz.tv

/** Static Home content: this candidate is never passed to Media3 until the policy allows it. */
internal data class HomeStartCard(val action:ResumePolicy.Action,val channel:MainActivity.Channel?=null,
    val awaitingChoiceWithLastAvailable:Boolean=false){
    val title:String get()=when(action){
        ResumePolicy.Action.CONFIGURE->"Configurar listas IPTV"
        ResumePolicy.Action.CHOOSE,ResumePolicy.Action.MISSING->"Escolher canal"
        ResumePolicy.Action.RESUME->"Continuar assistindo"
        ResumePolicy.Action.LOADING->"Carregando biblioteca"
    }
    val detail:String get()=when(action){
        ResumePolicy.Action.CONFIGURE->"Nenhum canal disponível"
        ResumePolicy.Action.MISSING->if(awaitingChoiceWithLastAvailable)"Abra a Biblioteca e escolha o que assistir"
            else "O último canal não está mais disponível"
        ResumePolicy.Action.CHOOSE->"Abra a Biblioteca e escolha o que assistir"
        else->""
    }
    val hint:String get()=when(action){
        ResumePolicy.Action.CONFIGURE->"OK · Abrir configurações de listas"
        ResumePolicy.Action.CHOOSE,ResumePolicy.Action.MISSING->"OK · Abrir Biblioteca"
        ResumePolicy.Action.RESUME->"OK · Assistir em tela cheia"
        ResumePolicy.Action.LOADING->""
    }

    fun key():String=action.name+":"+channel?.let{ChannelIdentity.key(it)}.orEmpty()
}
