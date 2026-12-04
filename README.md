# Cajuz TV — 0.2.0 (fundação do launcher)

Branch experimental separada de cajuz-tv. Base Free My TV (MIT), fixada no commit eb943afe0b713b2b947c096ee1e7ff0ee0430a40. O workflow importa a base e aplica tools/prepare-launcher.py antes de compilar. A licença original é incluída nos assets. O botão Live TV da base abre o módulo IPTV interno, não outro aplicativo. O pacote br.com.cajuz.tv é preservado; assinatura debug provisória, Android 8+. A Home ainda usa a interface upstream; o menu lateral e o vídeo embutido serão a próxima etapa. Recomendações requerem as integrações configuradas no launcher. A atualização upstream está desabilitada.

## IPTV
Lista IPTV-ORG Global pré-configurada e ativa, Brasil pré-configurada e inicialmente desativada. O usuário pode editar URL, desativar, reativar, excluir ou importar listas. Desativação preserva dados, favoritos, visibilidade e EPG. Canais ocultos continuam ocultos após atualização; ocultação por identidade global e seleção múltipla serão implementadas na etapa de deduplicação. Somente fontes autorizadas. HTTP é permitido para listas selecionadas pelo usuário; prefira HTTPS.

## Compilação
GitHub Actions Cajuz Launcher APK. APK debug para homologação, não distribuição definitiva. A assinatura permanente ainda requer chave protegida.

## 0.3.0
Home nativa CajuzHome, navegação lateral Início, Favoritos, TV ao vivo, Filmes, Séries, apps fixados e Configurações. Recomendações via Recs da base, arte e títulos reais conforme chaves e serviços configurados. TV ao vivo e favoritos abrem o player interno; vídeo embutido e canais diretamente na Home serão implementados na etapa de reprodução. Configurações IPTV e Free My TV acessíveis no mesmo menu; assinatura provisória.

## 0.4.0
Player Media3 na Home (LivePreview). Recupera a última transmissão que chegou ao estado READY, valida lista ativa e canal não oculto antes de reproduzir. Sem histórico, pede seleção do primeiro canal. A Home libera o player ao sair e reabre ao retornar; tela cheia é a atividade IPTV interna. EPG local em cache quando carregado. Não há fallback de fontes nem garantia de reprodução sem interrupção na transição para tela cheia. A versão continua debug, sem validação em aparelho físico.