# Cajuz TV: compilação, assinatura e instalação

Pacote: `br.com.cajuz.tv`. Android 8.0+ (API 26). Candidata deste PR: `1.4.1-alpha4`, build 35. O APK de teste deve ser uma compilação release assinada, nunca uma compilação debug.

## Compilar e assinar

O workflow `Cajuz Launcher APK` da branch `cajuz-launcher` usa Java 17, Android SDK 35, Gradle 8.10.2 e o Free My TV fixado. Ele executa `testDebugUnitTest` e `assembleRelease` e só publica APK após validar a assinatura permanente e produzir `SHA256SUMS.txt`.

O único secret usado pelo workflow é `CAJUZ_TV_SIGNING_CONFIG`. O proprietário cadastra a configuração permanente existente em **Settings → Secrets and variables → Actions**. O formato esperado é documentado no workflow. Nunca envie o conteúdo do secret, a chave ou a senha ao repositório, chat ou artefato. Não gere uma nova chave para destravar uma compilação: o usuário não conseguiria atualizar por cima. Se o secret estiver ausente ou o certificado divergir, o workflow falha sem fallback para debug. A assinatura local autorizada com a mesma chave é uma alternativa; o APK não assinado não é um artefato de distribuição.

## Atualizar na TV

Uma atualização por cima exige o mesmo pacote, o mesmo certificado e um código de versão superior. A alpha3 assinada usa o mesmo certificado verificado da alpha2. Para atualizar, use apenas uma alpha4 assinada com esse certificado; não desinstale para corrigir um erro genérico de instalação. Se o Android informar conflito de assinatura, confirme primeiro qual APK já está instalado. Faça e valide um backup pelo menu de IPTV antes de qualquer remoção. O backup deve permanecer privado: URLs de listas podem conter credenciais.

Mantenha o launcher original disponível para recuperação. Não desative nem remova componentes do sistema para instalar este APK.

## Verificar uma entrega

Confira o SHA-256 do arquivo, ateste pacote, versão e certificado com as ferramentas do Android SDK, e consulte o relatório de testes. Isso não substitui o teste do controle, player, tema e reinicialização com uma TV real; veja [HOMOLOGACAO.md](HOMOLOGACAO.md).
