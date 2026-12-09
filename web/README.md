# Plume Web

Version Web de Plume, avec les polices et les thèmes d’Android. La bibliothèque, la recherche,
les notes simples, l’éditeur Markdown, les couleurs, les tags, les épingles et la corbeille
fonctionnent dans le navigateur. Les notes sont enregistrées dans IndexedDB sur cet appareil.

## Lancer le Web

Depuis la racine du dépôt, utiliser Node.js 22 ou une version ultérieure.

```sh
npm --prefix web ci
npm --prefix web run dev
```

Ouvrir http://localhost:5173. Pour tester le service worker et l’installation, utiliser la
version de production.

```sh
npm --prefix web run build
npm --prefix web run preview
```

## Importer des notes Android

Dans **Paramètres → Importer un dossier Plume**, sélectionner le dossier exporté ou synchronisé
depuis Android. Les fichiers `.txt` et `.md` du dossier et son éventuel `.plume-index.json` sont lus.
On peut aussi sélectionner les fichiers ensemble via **Importer des fichiers**.
L’import conserve les identifiants et les métadonnées disponibles. Une version modifiée
réimportée est conservée à côté de la version déjà présente. Dans l’éditeur, **Options → Exporter**
enregistre une copie TXT ou Markdown sur l’ordinateur.

Les échanges manuels se font aussi par fichiers. Un effacement des données du site efface les copies et modifications locales encore en attente.

## GitHub Pages

Dans **Settings → Pages**, sélectionner **GitHub Actions** comme source. Le workflow
**Publish Plume Web** construit et publie le dossier `web/dist`. Il peut être lancé manuellement
dans **Actions**. L’adresse prévue est https://xcn02.github.io/Plume/.

Le service worker conserve les fichiers de l’application sur l’appareil après un premier
chargement. Pages héberge les fichiers de l’application. Les notes restent dans le navigateur
où elles ont été créées ou importées.

## Travailler dans un dossier synchronisé

Dans **Paramètres → Stockage synchronisé**, choisir la source. Plume ouvre les fichiers
TXT/Markdown du dossier et son index Android. La commande **Synchroniser** vérifie les
versions et réécrit les fichiers modifiés dans le stockage choisi. Les notes purement
locales restent dans leur propre espace. IndexedDB conserve une copie de travail et les
modifications en attente. En cas de conflit, ouvrir **Notes à vérifier** pour comparer avant
de choisir la version. La corbeille du Web masque la copie locale.

- **kDrive / WebDAV.** Utiliser l’adresse WebDAV HTTPS du dossier exact, l’identifiant
  et un mot de passe d’application. Le serveur doit répondre au prévol CORS pour
  `https://xcn02.github.io`, autoriser `PROPFIND`, `GET`, `PUT` et leurs en-têtes
  (`Authorization`, `Depth`, `Content-Type`, `If-Match`, `If-None-Match`). Pour modifier
  un fichier existant, un ETag fort doit être fourni par le serveur. Voir le
  [guide WebDAV kDrive](https://www.infomaniak.com/fr/support/faq/2409/se-connecter-a-kdrive-par-webdav).
- **Google Drive.** Dans le projet OAuth utilisé par Plume Android, autoriser
  `https://xcn02.github.io` dans les origines JavaScript du client Web. Dans Plume Web,
  saisir l’ID public de ce client et le lien du dossier Drive utilisé sur Android.
  Plume Web demande la portée `drive.file`. L’ouverture dépend des droits accordés
  sur ce dossier et ses fichiers. Une première connexion propose de charger Google
  Identity, puis d’autoriser le compte. Reconnecter Drive si le jeton expire.
- **Dossier sur l’ordinateur.** Dans un navigateur compatible, sélectionner le
  dossier synchronisé par un client de stockage ou disponible via un lecteur réseau.

Les mots de passe WebDAV et jetons Google restent en mémoire pendant la session. Le dépôt
et GitHub Pages servent le code de Plume. Si un serveur bloque les requêtes du navigateur,
un site statique ne peut pas forcer l’accès à ce serveur. Les notes chiffrées du coffre
sont exclues de ce parcours.
