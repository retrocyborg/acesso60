# Acesso60 1.1.1 (versionCode 2)

Base: branch `feature-alias-persistence-feedback` (1.1.0).

## Incorporado
- **core** (do pacote `v2-correcao-ligar-e-apps`): `Command.Call`, validação e política de risco
  (ligar exige confirmação), `CommandInterpreter` com "ligar/liga/ligue/chamar para <contato>" e
  "abrir/abre/abra/iniciar/executar <app>" com artigos e "por favor".
- **app** (do módulo `Acesso60.zip`, versão mais nova que o pacote v2): `CallCommandHandler` com
  `ContactPhoneMatcher` (não adivinha contatos ambíguos), `InstalledAppsSource`/`AppNameMatcher`
  (abrir qualquer app instalado), `OpenAppCommandHandler` com fallback para apps instalados,
  `<queries>` no manifest, `READ_CONTACTS`/`CALL_PHONE`, `RealAssistantController` e `MainActivity` atualizados.
- **Testes:** UT-06/UT-06b/UT-03c (interpretador) e UT-05c (risco) no `:core`.
- **Versão:** versionCode 1 → 2 (necessário para instalar por cima), versionName 1.1.0 → 1.1.1.

## Não incluído (não existe em nenhum dos arquivos enviados)
Envio direto de mensagem (`SendMessage`, `VoiceMessageCoordinator`, `MessageIntentFactory`,
`AndroidContactResolver`, `AutoSendRequests`, `SendButtonMatcher`) descrito em
`atualizacao-envio-direto-e-apps-instalados.md` (1.2.0).
