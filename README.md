# Acesso60

<p align="center">
  <img src="assets/logo.png" alt="Acesso60 Logo" width="128" />
</p>

**Assistente Android por voz, com foco em acessibilidade e execução controlada de comandos.**

O Acesso60 é um projeto acadêmico de Qualidade de Software. A proposta é ajudar pessoas — incluindo pessoas idosas — a realizar tarefas selecionadas no smartphone por meio de comandos de voz. O projeto prioriza feedback claro, validação das entradas e controle de risco.

## Como funciona

O fluxo previsto para um comando é:

1. O aplicativo reconhece a fala e a converte em texto.
2. O núcleo interpreta e valida o comando.
3. A política de risco decide se a ação pode prosseguir ou exige confirmação.
4. Um adaptador Android executa a ação autorizada.
5. O aplicativo informa o resultado sem apresentar detalhes técnicos ao usuário.

A arquitetura não pretende permitir automação irrestrita. Recursos ainda em planejamento não devem ser tratados como disponíveis.

## Estado do projeto

O projeto está em desenvolvimento. Consulte o [status RT03](docs/milestones/rt03-status.md) e o [roadmap](docs/milestones/roadmap.md) para distinguir o que está planejado, implementado e verificado. A existência de código, por si só, não comprova que uma função foi validada em um dispositivo.

## Por onde começar

- [Visão geral](docs/project/overview.md) — problema, público, objetivo e limites do MVP.
- [Arquitetura](docs/project/architecture.md) — componentes e fluxo técnico.
- [Requisitos](docs/engineering/requirements.md) — comportamentos previstos.
- [Estratégia de testes](docs/engineering/testing-strategy.md) — casos e evidências de qualidade.
- [Rastreabilidade](docs/engineering/traceability.md) — relação entre requisitos, implementação e testes.
- [Plano RT03](docs/milestones/rt03-plan.md) — entregáveis acadêmicos.
- [Status RT03](docs/milestones/rt03-status.md) — evidências e pendências.
- [Índice da documentação](docs/INDEX.md) — mapa dos documentos do projeto.

## Como contribuir

Antes de alterar código ou documentação, leia [Agents.md](Agents.md) e consulte o status e o roadmap. Registre resultados com data, procedimento, resultado observado e limitações. Marque como **A validar** aquilo que ainda não tiver evidência suficiente.

## Compilar e executar testes

O build Gradle oficial está na raiz do repositório. O módulo `:app` usa o
código Android em `Acesso60/app` e depende do módulo compartilhado `:core`.
Execute os comandos a partir desta pasta:

```powershell
.\gradlew.bat :core:test :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug
```

No macOS/Linux, use `./gradlew :app:assembleDebug`. O APK de depuração será gerado em
`Acesso60/app/build/outputs/apk/debug/app-debug.apk`.

Esta fonte incorpora os adaptadores Android de envio de mensagens documentados no
`CHANGELOG-1.2.1.md`. O envio pode ser manual quando o contato/app não puder ser resolvido
ou o serviço de acessibilidade não estiver ativo. A compilação e a operação em dispositivo
devem ser validadas após gerar o APK.

O botão de acessibilidade do sistema também inicia a escuta. Depois de instalar o APK, ative
o serviço do Acesso60 nas configurações de Acessibilidade e habilite o botão/atalho de
acessibilidade oferecido pelo Android.

Para consultar o estado das entregas e as limitações conhecidas, comece pelo
[status RT03](docs/milestones/rt03-status.md).
