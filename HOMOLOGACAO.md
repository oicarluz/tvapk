# Checklist de homologação 1.0.0-RC2
Estado inicial: testes físicos não realizados.
| Caso | Resultado exigido |
|---|---|
| Instalação limpa e primeira abertura | Home funcional, nenhum crash |
| Navegação D-pad e OK longo | Foco perceptível, retorno previsível, menu recolhível |
| Importar M3U por URL e arquivo | Listas válidas carregadas; falha não apaga dados anteriores |
| Desativar e reativar lista | Preferências e dados preservados |
| Ocultar individualmente, por país e categoria | Canais ausentes da Home, guia e busca; restauração funciona |
| Duplicatas e fontes alternativas | Emissoras regionais distintas; fallback sem loop |
| Último canal | Reabre conforme opção; não reabre ocultos |
| Abrir streaming e retornar | Player IPTV não fica ativo em segundo plano |
| XMLTV e GZ | Guia atual e próximo, IDs manuais, cache preservado após falha |
| Configuração celular | QR local, token expira, aprovação TV, sessão termina ao sair |
| Filmes, séries, apps | Recomendações reais, abrir serviços instalados, pin/reordenar |
| Televisão de baixa memória | Navegar por lista grande sem travamento; medir memória e tempo |
| Atualização assinada | Preserva preferências usando o mesmo certificado |
| Retorno ao launcher original | Procedimento funcional no modelo avaliado |
## Pendências para estável
- Homologação física em pelo menos dois modelos representativos.
- Assinatura permanente configurada e teste de atualização.
- Coleta externa IPTV-ORG EPG validada e fontes adicionais verificadas.
- Validar exportação e restauração RC2 na TV, incluindo arquivo inválido, cancelamento e preservação de favoritos; migração SQLite pendente.
- Medições de memória e reprodução contínua; teste de rede local.
- Listas adicionais do repositório Ramys não estão pré-configuradas; validar disponibilidade e direitos, formato e tamanho.
Não publicar como versão estável antes de resolver pendências críticas.
