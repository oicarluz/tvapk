# Cajuz TV — distribuição
Pacote: br.com.cajuz.tv. Android 8.0+ (API 26). Versão 1.0.0-rc2, versionCode 14.
## Builds
O workflow Cajuz Launcher APK na branch cajuz-launcher compila, testa, verifica a assinatura e publica o APK e SHA256SUMS.txt como artefato. Por padrão, o APK é debug e destinado apenas à homologação.
## Chave permanente
Use uma chave já pertencente ao proprietário do aplicativo, caso exista. Caso contrário, gere localmente uma chave RSA de 3072 bits com keytool, validade de pelo menos 25 anos, guarde cópias cifradas e não envie o arquivo nem senhas ao chat ou Git. Em Secrets and variables > Actions do repositório, configure:
- CAJUZ_TV_KEYSTORE_B64: keystore codificada em base64.
- CAJUZ_TV_STORE_PASSWORD: senha do keystore.
- CAJUZ_TV_KEY_PASSWORD: senha da chave.
- CAJUZ_TV_KEY_ALIAS: alias.
Em Variables, configure CAJUZ_TV_CERT_SHA256 com o SHA-256 do certificado obtido localmente com keytool -list -v.
Execute manualmente o workflow na branch cajuz-launcher com signed=true. O runner apaga o keystore temporário, não o envia ao artefato e exige coincidência da impressão digital. Não há fallback silencioso para debug.
A chave privada nunca deve entrar no repositório. Perder a chave inviabiliza atualizar instalações assinadas com ela.
## Instalação
O APK precisa estar assinado com o mesmo certificado da versão instalada para atualizar sem perder dados. APKs debug de runners diferentes podem ter certificados distintos. Não desinstale uma versão com listas e favoritos importantes sem exportar e verificar o backup em Configurações > Backup e restauração. O backup RC2 não inclui todos os dados do Free My TV nem guias XMLTV locais. Guarde o arquivo privadamente, pois URLs podem conter credenciais.
No Android TV, instale pelo gerenciador de arquivos ou ADB, habilitando a instalação de fonte externa apenas durante a operação. A opção de launcher padrão depende do fabricante. Preserve a possibilidade de voltar ao launcher original; não remova componentes do sistema.
## Verificação
Compare SHA256SUMS.txt com o arquivo baixado e consulte o resultado dos testes. Uma compilação aprovada não comprova reprodução de todos os canais nem estabilidade física.
