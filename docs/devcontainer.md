# Le devcontainer de mcp-tool-choice-test, ligne par ligne

Note pour l'auteur, en français (le reste du dépôt est en anglais).

## C'est quoi

Un devcontainer, c'est l'atelier du projet décrit dans un fichier : l'image de base, le JDK, les extensions de l'éditeur et la commande de préparation. VS Code, IntelliJ ou GitHub Codespaces lisent `.devcontainer/devcontainer.json` et ouvrent le dépôt dans un conteneur construit à l'identique pour tout le monde.

## Objectif

Ouvrir le dépôt et lancer `./mvnw verify` tout de suite, vert, sans rien installer sur le poste (ni JDK 25, ni Maven, ni clé de modèle).

## Pourquoi

- Un contributeur sous Windows ou avec un JDK 21 ne doit pas perdre une heure avant son premier test.
- Le dépôt promet « 0 $ et aucune clé en CI » : le conteneur rejoue les cassettes exactement comme la CI.
- Les versions sont figées (image, feature) : le conteneur de demain est celui d'aujourd'hui. On les monte à la main, dans une PR relue.

## Comment

Le fichier, dans l'ordre :

```json
"name": "mcp-tool-choice-test",
```
Le nom affiché par l'éditeur (barre d'état, liste des conteneurs). Aucun effet technique.

```json
"image": "mcr.microsoft.com/devcontainers/java:3.1.9-25-trixie",
```
L'image officielle Microsoft des devcontainers Java. Le tag se lit en trois morceaux : `3.1.9` est la version de l'image (figée, au lieu de `latest` ou `25` qui bougent), `25` le JDK installé, `trixie` la Debian de base. Elle contient déjà git, un utilisateur `vscode` non root et SDKMAN.

```json
"features": {
  "ghcr.io/devcontainers/features/java:1.8.2": {
    "version": "25",
    "jdkDistro": "graalce"
  }
},
```
Une feature est un morceau d'installation réutilisable, publié comme une image OCI (ici sur ghcr.io) et figé par sa version (`1.8.2`, pas `1`). La feature `java` installe par SDKMAN un JDK 25 de distribution `graalce` (GraalVM Community) et le rend JDK par défaut. Pourquoi en plus du JDK de l'image : la règle des projets Java de l'auteur est « GraalVM partout, même en local » ; l'image officielle n'existe qu'avec le JDK Microsoft. Maven n'est pas installé : le dépôt a son wrapper (`./mvnw`), qui télécharge la version de `.mvn/wrapper/maven-wrapper.properties`.

Pas de feature `docker-in-docker` : aucun test n'en a besoin. Les deux serveurs des tests (le serveur MCP Spring AI et le serveur témoin) démarrent dans la JVM des tests. Si un jour un test lance un serveur MCP tiers en conteneur (Testcontainers), ajouter `"ghcr.io/devcontainers/features/docker-in-docker:4.1.4": {}`.

```json
"remoteEnv": {
  "ANTHROPIC_BASE_URL": "${localEnv:ANTHROPIC_BASE_URL}",
  "ANTHROPIC_AUTH_TOKEN": "${localEnv:ANTHROPIC_AUTH_TOKEN}",
  "ANTHROPIC_API_KEY": "${localEnv:ANTHROPIC_API_KEY}"
},
```
Les variables du modèle sont relues sur le poste au moment d'ouvrir le conteneur (`${localEnv:…}`), jamais écrites dans un fichier du dépôt. Absentes, elles valent une chaîne vide, et `./mvnw verify` passe quand même : les tests `@Tag("model")` sont exclus et les autres rejouent des cassettes.

```json
"hostRequirements": {
  "cpus": 2,
  "memory": "4gb"
},
```
Le minimum demandé à la machine hôte (utilisé par Codespaces pour choisir la taille de la machine). Deux contextes Spring Boot et PIT tiennent dans 4 Go.

```json
"postCreateCommand": "./mvnw -q -DskipTests dependency:go-offline",
```
Lancée une seule fois, à la création du conteneur : télécharge Maven (par le wrapper), les plugins et toutes les dépendances, sans lancer les tests. Le premier `./mvnw verify` ne télécharge plus rien. Vérifié sur le poste : la commande passe même quand les modules du dépôt ne sont pas encore installés dans `~/.m2`.

```json
"customizations": {
  "vscode": {
    "extensions": [
      "vscjava.vscode-java-pack"
    ]
  }
}
```
Les extensions VS Code installées dans le conteneur : le pack Java de Microsoft (langage Java de Red Hat, débogueur, lanceur de tests JUnit, Maven). IntelliJ ignore ce bloc.

## Exemple concret

1. Ouvrir le dossier dans VS Code, « Reopen in Container ».
2. Attendre la fin de `postCreateCommand` (téléchargements, une fois).
3. `./mvnw verify` : 4 modules, les tests de rejeu contre le vrai serveur MCP Spring AI passent sans clé.
4. Avec les variables Anthropic posées sur le poste : `./mvnw verify -pl spring-ai -am -Dexcluded=none -Dgroups=model` appelle le vrai modèle (quelques dixièmes de centime avec Haiku).

## Ce qui a été vérifié, et ce qui ne l'a pas été

- Vérifié : le JSON est valide et conforme au schéma officiel `devContainer.base.schema.json` (dépôt `devcontainers/spec`, validé avec `jsonschema` 4.26) ; les options `version` et `jdkDistro` existent dans la feature `java` ; le tag d'image `3.1.9-25-trixie` et la feature `1.8.2` existent sur leurs registres ; `postCreateCommand` passe sur le poste.
- Pas vérifié : le conteneur n'a pas été construit ni lancé (la VM podman du poste servait à une autre session). À faire au premier essai : construire, puis vérifier que `java -version` affiche GraalVM 25 et que `./mvnw verify` est vert.
- Avec Podman au lieu de Docker : réglage VS Code `"dev.containers.dockerPath": "podman"`, VM démarrée pour l'occasion (`podman machine start`) et arrêtée après (`podman machine stop`).
