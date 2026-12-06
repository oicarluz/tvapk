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

## 0.5.0
Configurações > Visibilidade dos canais: filtros por lista, estado, categoria, país e nome; seleção de resultados e ocultação/reexibição em massa; regras persistentes para categoria e país, inclusive novos canais. País identificado apenas por código ISO explícito ou sufixo de tvg-id compatível. Regras prevalecem sobre ajustes individuais. A Home usa as mesmas regras. Importação M3U incremental, limite de 30 mil entradas por fonte e 110 Mi caracteres; listas maiores são recusadas sem substituir o cache anterior. O armazenamento continua JSON. Deduplicação entre fontes na próxima etapa.

## 0.6.0
Identidade compartilhada para canais com tvg-id e país reconhecível; sem identificador confiável não se agrupam nomes de diferentes provedores. Preferência por fonte e qualidade declarada no nome (não resolução medida), deduplicação nas grades, favoritos e ocultação compartilhados e migração das preferências existentes. Fallback entre URLs distintas de listas ativas na Home e tela cheia; timeout de conexão inicial de 22 segundos por tentativa. Não contorna autenticação ou restrições de transmissão. Testes físicos ainda pendentes.

## 0.7.0
Home com menu lateral recolhível conforme foco, canais favoritos diretamente acessíveis, TV ao vivo e Favoritos com player embutido e seleção por controle remoto. Canais lidos em segundo plano, deduplicados e filtrados por visibilidade/lista ativa; logos com fila limitada. A grade completa, busca e ajustes continuam no módulo IPTV. A troca entre Home/Favoritos/TV ao vivo conserva a instância do player, mas o fullscreen ainda utiliza outra atividade. Ícones de apps recolhidos usam iniciais provisoriamente. Testes em TV e assinatura permanente pendentes.

## 0.8.0
Guia visual XMLTV em janelas de três horas, filtro de favoritos, associação manual de IDs EPG e fonte compartilhada além das fontes individuais. Cache validado e substituído atomicamente, atualização ao abrir IPTV quando o cache tem mais de seis horas, atualização manual, leitura XML/GZ progressiva com limite de 100 MiB descompactados. Home mostra programa atual e próximo quando disponíveis. A geração externa via IPTV-ORG EPG requer seleção e validação de fontes autorizadas; não há URL pública presumida nem coleta configurada ainda. Horários seguem fuso do dispositivo. Testes em TV pendentes.

## 0.9.0
Catálogo cinematográfico: capas e serviços reais via Recs, filtros por serviço e busca limitada às recomendações disponíveis (não busca global TMDB), detalhes com abertura de título quando há deep link e do serviço nos demais casos. Continue assistindo via WatchNext/Plex quando os provedores e permissões oferecem dados; imagens por WatchArt e progresso informado pelo serviço. Ícones reais dos aplicativos instalados, fixação/desafixação e reordenação via OK longo, correção da lista inicial nula. Sem chave TMDB ou serviços configurados não se inventam recomendações. A reprodução continua nos serviços autorizados e sujeitos à conta. Não foram realizados testes físicos.

## 0.10.0
Configurações organizadas por área no launcher. Preferências persistentes: inicialização com prévia, tela cheia no primeiro resume ou sem autoplay; visibilidade de fileiras da Home, menu automático/expandido/compacto, cor de destaque do launcher, som da prévia, fallback, proporção do vídeo e intervalo EPG. Configurações avançadas de streaming, controle e sistema reaproveitam as telas originais acessíveis por atalhos categorizados. Não há reimplementação integral das telas upstream nem backup, PIN parental ou assinatura permanente nesta versão. Teste em TV pendente.

## 0.11.0
Configurações > Configurar pelo celular. Servidor HTTP temporário vinculado a IPv4 privado de Wi-Fi/Ethernet, porta dinâmica, token aleatório de 192 bits no QR, sessão de 10 minutos, encerramento ao sair da tela/pausar atividade, confirmação individual na TV. Interface móvel para adicionar URL M3U, ativar/desativar fontes existentes, configurar EPG compartilhado e escolher inicialização. Não expõe URLs antigas, não aceita exclusão remota. HTTP sem TLS: usar apenas rede privada confiável e evitar credenciais em URLs. Não há acesso externo, sincronização em nuvem ou controle remoto de reprodução. Testes físicos e validação de rede pendentes.

## 0.12.0 — auditoria
Grades paginadas (6 categorias por página, 12 cards por fileira, 24 por página de categoria), fila de logos limitada, cache de imagens por bytes, descarte de callbacks após fechamento, preservação de foco em atualizações da Home e liberação de player em segundo plano. Ordenação de fontes antes da deduplicação por URL, validação de URL nula e expiração da sessão móvel corrigidas. Testes unitários de identidade, ocultação, qualidade, importação mínima e URL adicionados ao CI. Ainda há persistência JSON e parsing de guias em memória; não é uma migração SQLite. Testes em TV física, assinatura permanente e coleta externa EPG continuam pendentes.

## 1.0.0-rc1 — candidata à homologação
Correção de compilação da 0.12.0: o callback de atualização da Home usa referência de método, evitando leitura de campos finais antes do construtor. O CI exige testes de regressão e verificação criptográfica do APK. A compilação automática continua debug; compilação assinada permanente é manual e falha se as credenciais ou a impressão digital esperada não estiverem disponíveis. Consulte DISTRIBUICAO.md e HOMOLOGACAO.md. Não é uma versão estável homologada.

## 1.0.0-rc2
Backup manual local com Android Storage Access Framework: exportação compactada da biblioteca e das preferências Cajuz permitidas, validação de formato, tamanho e campos antes da confirmação, restauração substitutiva com escrita atômica da biblioteca e tentativa de rollback em falha de preferências. Não exporta chaves de API, conta de streaming, apps fixados do Free My TV ou caches XMLTV. URLs podem conter credenciais e o arquivo não é cifrado. Limite 32 MiB descompactados, 100 listas e 100 mil entradas; uma biblioteca maior exige outra estratégia. Teste físico pendente.

## 1.1.0-rc1 — Home TV-first
Home em Kotlin/Compose Foundation e TV Material, sem menu de abas. Faixa de relógio/busca/perfil, vídeo real à esquerda, favoritos e banners de apps, Continue assistindo, seletores independentes para Séries e Filmes. Player Media3 único durante Home/miniatura/tela cheia, áudio mudo fora de tela cheia. As telas administrativas antigas continuam acessíveis pelo perfil. Fontes de TV enviadas (Canais, CanaisBR01 a BR04) cadastradas desativadas; a IPTV-ORG padrão permanece. Filmes-Series.m3u8 é importada sob demanda em SQLite, classificada por categoria/episódio e separada das recomendações dos apps; atualizações inválidas preservam o cache. Fontes vazias ou fora dos limites não são consideradas funcionais. Backup não inclui o cache VOD (reimportável). Teste físico e assinatura permanente pendentes.

## 1.1.0-rc2
Ocultação em lote com acesso direto da grade, busca, categoria e favoritos da Home. Barra de ações fixa, seleção pela linha inteira com OK, seleção por página ou de todos os resultados, ocultação/reexibição direta com confirmação. Filtros limpam seleção para evitar ações fora do escopo. Reexibição elimina aliases em uma passagem; regras persistentes continuam valendo. Backup e preferências preservados.

## 1.1.1
Home TV-first revisada com canvas proporcional a 720 unidades, cabeçalho sem caixas permanentes, hero real 16:9, nomes sem duplicação, fileiras compactas e miniatura a partir do conteúdo. Controle D-pad determinístico com estado de linha/item, memória por fileira e captura antes do remapeamento do upstream; PlayerView não participa do foco. Testes unitários de navegação incluídos; validação física necessária.

## Assinatura permanente — obrigatória
O CI não publica APKs com chaves de debug temporárias. Configure o repository secret `CAJUZ_TV_SIGNING_CONFIG` com o JSON privado fornecido ao responsável pelo projeto. Não coloque a chave ou senha no repositório. A impressão digital pública do certificado foi fixada no workflow: `a4c522737cdb7510f5dc38f9dcd7b460ae8119aa637425009458d9dac1093f38`. O CI valida a assinatura antes de publicar o APK release. Após migrar uma única vez de uma instalação de debug (backup, launcher original, desinstalação, instalação do APK assinado e restauração), versões futuras com o mesmo applicationId, versionCode crescente e certificado poderão ser instaladas como atualizações. Não regenere a chave.


## 1.2.0 — Liquid Glass
Home em uma tela: player 16:9, programação atual/seguinte, favoritos, apps fixados. Temas rosé/vermelho e preto/verde com iluminação estática discreta e superfícies translúcidas de baixo custo, sem blur em tempo real. Tema alternável no cabeçalho e nas configurações, persistente no backup. Setas esquerda/direita trocam todos os canais visíveis quando o player está selecionado, cima/baixo alternam linhas, OK tela cheia e retorno sem reiniciar o stream. Ocultação em lote diretamente no cabeçalho de favoritos. Catálogos não aparecem na Home; telas administrativas anteriores preservadas. Assinatura permanente obrigatória.


## 1.3.0-alpha1 — etapa 1/7: launcher seguro
A atividade mantém HOME, DEFAULT, LEANBACK_LAUNCHER e singleTask. HOME retorna à tela principal e fecha tela cheia sem nova sintonização; BACK não finaliza a Home. Atalhos HDMI e rede. Seleção preferencial via Settings do Android, ADB explícito somente se houver launcher de retorno disponível. Desativação de pacotes e retomada forçada em jobs de boot/verify removidas. A recuperação ADB de versões antigas continua acessível com confirmação. Validação física de HOME, standby e HDMI depende do firmware TCL. Listas, favoritos, ocultação em lote e temas preservados. A chave permanente e applicationId não mudam. Reprodução e EPG avançados pertencem às próximas etapas.


## 1.3.0-alpha2 — etapa 2/7
Inicialização automática com último canal visível, primeiro favorito ou primeiro canal; espera da biblioteca antes de exibir vazio. Player único na Home/tela cheia; preferência de som aplicada (mudo por padrão). Estados de carregamento, ausência de conexão, erro e áudio sem vídeo; reconexão após retorno da rede, nova tentativa manual ou próximo canal. Limite de quatro fontes por tentativa, timeout de 25 segundos e invalidação de callbacks de mídias anteriores. Cache e leitura EPG separados da sintonização; atualização EPG ampliada na etapa 3. Testes unitários da política de inicialização e recuperação. Nenhum dado de listas/ocultações é removido.


## 1.3.0-alpha3 — etapa 3/7
Numeração lógica persistente por identidade de canal, usa tvg-chno/channel-number quando livre, preserva números ocultos e desativados, edição manual com validação de conflito. Backup compatível com formato anterior. EPG indexado em cache limitado, prioridade XMLTV da lista > fonte compartilhada > epg.pw Brasil (guia independente, disponibilidade não garantida); consulta pelo ID exato/associação manual, sem correspondência heurística. Renovação conforme intervalo configurado enquanto Home ativa, com espera de 15 minutos entre falhas. Sinopse, número, programa atual e seguinte. Teclas numéricas e ordenação de favoritos na etapa 4/5. Testes de alocação de números.


## 1.3.0-alpha4 — etapa 4/7
Zapping por foco após 400ms, cancelado em nova navegação, saída da fileira, diálogo, OK, mudança de biblioteca ou pausa. OK curto no favorito sintoniza e abre tela cheia, OK longo abre menu sem disparar nova sintonia pendente. CH+/CH− e setas no player percorrem números permanentes de canais visíveis; teclado numérico até seis dígitos, timeout de 1200ms e confirmação OK. Feedback para número inexistente. Ocultar em lote deixa o título e passa ao menu contextual/configurações. Foco inicial no player e memória de cada fileira preservados. Quatro testes unitários novos da política de zapping. Reordenação e ações diretas dos favoritos na etapa 5.


## 1.3.0-alpha5 — etapa 5/7
Favoritos com ordem persistente por identidade, incluindo canais ocultos; menu OK longo para mover à esquerda/direita, remover favorito, ocultar individualmente, ocultar em lote. Mutações atômicas no leitor da biblioteca. Banners Leanback de atividade com fallback ao banner do app e ícone/nome; indicadores de canal ao vivo. Cards Adicionar, Fixar app e Todos os apps no fim das fileiras. Broadcasts de pacote adicionados/removidos/substituídos/alterados atualizam os cards e invalidam banners, removendo pins desinstalados (não durante atualização). Preferências de ordem de favoritos incluídas no backup. Testes unitários de ordenação. Layout, dimensões e modularização final na etapa 6.


## 1.3.0-beta1 — etapa 6/7
Home modular: HomeScreen, HeroPlayer, NowPlayingPanel, ChannelRow, PinnedAppsRow, HomeRail, FocusCard e LauncherToolbar. TvHomeView mantém o estado/navegação. HomeLayout calcula a área segura de 5%, proporção 16:9, dimensões idênticas de ambas as fileiras e espaço de foco (1,06x, 2dp branco, 180ms). Player em TextureView único com clip nativo; transição de 220ms. Textos a partir de 20sp; painel EPG com sinopse, próximo programa e indicação contextual; sem duplicação de programação sobre vídeo da Home. Temas claro/escuro preservados, iluminação mais discreta. Testes unitários de geometria; validar visual e recorte na TV real, respeitando o modo FIT em transmissões não 16:9.


## 1.4.0-alpha1 — recuperação da base nativa (etapa 1/7, transição)
O atalho de configurações abre SettingsActivity original, com a categoria IPTV desenhada na mesma SettingsView e navegável por controle/TalkBack. O submenu expõe as funções existentes de listas, visibilidade, favoritos, guia, som e backup. As telas IPTV legadas permanecem temporariamente acessíveis por essas rotas. O tema da Home consulta Prefs/HomeData, migrando glassTheme quando não houver tema nativo escolhido. Os renderizadores Compose ainda permanecem na Home; a substituição por Scene/Frost/HomeView e o player único são etapas seguintes. Restaura a entrada física TV do Free My TV, sem redirecioná-la para IPTV. Preserva as correções de seleção segura do launcher, dados e applicationId. A atualização pelo upstream não é oferecida no menu do fork.


## 1.4.0-alpha2 — integração visual da Home (etapa 2/7)
Integração incremental: a composição IPTV mantém seus três blocos e a superfície de vídeo existente; o adaptador NativeGlass utiliza diretamente Scene/Frost/GLASS/LIQUID originais, com fundo neutro claro/escuro do HomeView e amostra de vidro estática (não aplica refração sobre o vídeo). HomeApps.shelf e estilos de marca de HomeView fornecem os cards e entradas, preservando a ordem nativa e a opção de recentes primeiro; o editor Shelf original é aberto por + Fixar e OK longo. Botões superiores usam HomeApps.topButtons/Symbols, mantendo busca, rede e acesso obrigatório a Settings. Recent Apps nativo ainda não integrado e fica fora da barra. O grid Todos os apps continua legado nesta etapa. Prefs/HomeData controlam tema. Não substitui ainda toda a HomeView original; Compose continua como adaptador dos três blocos até concluir o player e a navegação. A assinatura e os dados IPTV não mudam.


## 1.4.0-alpha3 — player único (etapa 3/7)
Biblioteca e guia encaminham a identidade do canal à HomeActivity singleTask; HomePlayback é o único criador de ExoPlayer. LivePreview só decodifica dados antigos. OK em tela cheia abre controles temporários por 4s; Voltar fecha controles e depois retorna à Home. Faixas de áudio/legendas reais do Media3, seleção de fontes, imagem, programação, favoritos, ocultação e reconexão. Buffering com quadro existente só avisa após 1s. Preserva numeração e biblioteca. A navegação de retorno da lista passa pela Home; diálogos ainda Android nativos. Testar na TV com streams reais.


## 1.4.0-alpha4 — configurações e destinos (etapa 4/7)
Central SettingsActivity única: removida renderização das antigas configurações. Submenu IPTV inclui configuração pelo celular com encerramento da sessão em onPause. MainActivity deixa de oferecer segunda Home e menu lateral; navegação superior de TV e busca; destinos administrativos com retorno ao menu de origem. Tons neutros e foco branco alinhados ao menu nativo. Gerenciamento de canais e regras de visibilidade serão reconstruídos na etapa 5; limpeza das opções upstream de conteúdo desativado e backup conjunto na etapa 6. Nenhum dado apagado.


## 1.4.0-alpha5 — biblioteca de canais (etapa 5/7)
Gerenciador ListView reciclável, sem paginação, com filtros Todos/Visíveis/Ocultos, país, categoria, lista ativa, busca por nome/número, contadores e modo separado de operações em lote. OK alterna visibilidade; OK longo permite seguir regras ou selecionar. Regras por país/categoria com contagem, seleção todos/nenhum, confirmação e desfazer última alteração na sessão. Exceções individuais shownChannels integram Home, player, biblioteca, backup e leitura de backups anteriores; listas desativadas continuam indisponíveis. Números, favoritos e listas preservados. A tela de gerenciamento lista fontes ativas, regras abrangem também fontes inativas. Alterações persistem atomicamente no arquivo da biblioteca; ainda requer teste de latência em TV com >11 mil canais.


## 1.4.0-alpha6 — migração e integração (etapa 6/7)
Backup v2 unificado inclui o snapshot allowlist original de Backup/BackupRules do Free My TV; conserva numeração, ordem, regras e exceções IPTV. Importa backups Cajuz v1 sem alterar launcher e JSON nativo v1 sem alterar IPTV. Validação, confirmação e rollback em caso de falha; controle remoto somente compatível segundo regra original. Um destino de backup pelo menu nativo; preferências de tema nativas controlam a apresentação de páginas IPTV. Migração do tema legado executada apenas uma vez. Home Settings mantém o renderizador e os editores originais, filtrando opções de recomendações e widgets não integrados mediante mapeamento lógico compartilhado. Alguns recursos originais (drawer de apps, recents, fundos de fotos e indicadores) ainda não foram recuperados na Home; não os considerar homologados. A integração do tema claro em diálogos nativos não está completa. Nenhuma lista apagada.


## 1.4.0-rc1 — auditoria e otimização (etapa 7/7)
ChannelIndex construído no leitor de biblioteca: sintonia numérica O(log n), zapping por vizinho e alternativas disponíveis sem reabrir JSON a cada canal. Teste de 12 mil entradas; preserva números de cinco dígitos. Controles não expiram enquanto OK está pressionado, confirmação numérica cancela timeout, opções de reconexão acessíveis no erro. Reset de seleção de faixas ao trocar transmissão, fundo preto neutro em tela cheia, manutenção do foco ao remover cards. Remove atualização de recomendações e atualizações redundantes da shelf. Todos os apps usa catálogo HomeApps e agrupamento nativo, em diálogo, sem abrir o antigo menu lateral. A gaveta visual original e Recent Apps ainda não estão integralmente integrados; o menu não deve prometer funções ausentes. Não inicia importação/EPG automática enquanto gerencia visibilidade. Não declarar estável antes de validar na TCL com biblioteca grande, alternância Home/tela cheia, áudio, legendas, HDMI, controle remoto, backup, tema, restauração e recuperação do launcher. Workflow normal ainda depende de secret permanente; handoff privado para assinar o APK.


## 1.4.1-alpha1 — fundação visual (etapa 1/7)
CajuzVisualTokens reúne a paleta neutra de HomeView, estados de foco, contraste e raios. GlassPalette e NativeGlass reutilizam os mesmos valores; CajuzDesign conecta os controles IPTV à paleta e às fontes Inter do Ui original, bem como aos diálogos Android claro/escuro escolhidos via CajuzTheme/Prefs. A configuração de tema nativa (inclusive automático e horário) permanece a única fonte. Testes de contraste acrescentados. A busca, biblioteca e administração ainda usam os layouts legados temporariamente; a migração de telas, os pop-ups próprios para TV e a gaveta original são etapas posteriores. Nenhuma mudança de pacote, certificado, dados, controle remoto ou motor de reprodução. Homologação física e assinatura pendentes.


## 1.4.1-alpha2 — busca integrada (etapa 2/7)
A lupa e os atalhos de busca abrem a camada ChannelSearchScreen na Home, sem iniciar o layout IPTV legado. Reutiliza NativeGlassScene, FocusCard, paleta e fonte da Home. Índice imutável construído no leitor de canais, consultas em executor separado, grid virtualizado de quatro colunas, filtros por favoritos/país/categoria/lista, nome sem acentos e números de até seis dígitos, ações contextuais por OK longo. Voltar da reprodução restaura a busca e seleção; Home limpa a rota. A entrada de texto e seletores ainda usam os diálogos Android tematizados da etapa 1. Testes de índice com 12 mil canais. Homologação em TV, latência real, assinatura permanente e migração das demais telas pendentes.
