# Plume 🪶

Plume is a modern, lightweight, privacy-first offline-first Android notes application built with **Kotlin**, **Jetpack Compose**, and **Material Design 3**. It supports both simple text notes (`.txt`) and Markdown notes (`.md`), with robust multi-provider synchronization and a secure AES-256-GCM encrypted Private Vault.

---

## ✨ Key Features

- **Dual Format Notes**: Create fast plain text notes or rich Markdown documents.
- **MarkText & Local Workspace Integration**: Link any local folder (`Documents/MarkText`, etc.) to list, open, and edit `.md` and `.txt` files directly in place.
- **Multi-Provider Sync**: Use synced folders (SAF, including kDrive and DAVx5), WebDAV (including Nextcloud), CalDAV (`VJOURNAL`), or Google Drive.
- **Encrypted Private Vault**: Hide sensitive notes behind AES-256-GCM encryption with biometric authentication (Fingerprint / Face unlock) and customizable secret triggers (e.g. `/pv` or secret PIN in search).
- **Smart Paste & Auto-Coloring**: Automatically clean and convert HTML/rich clipboard content into clean Markdown or formatted spans, with smart note color suggestions.
- **Interactive Home Screen Widgets**: Full-screen note widgets and colorful sticky note (Post-it) widgets configured to display any note or external file directly on your home screen.
- **Version History & Trash**: Built-in revision history, soft delete, and trash recovery.

---

## 🚀 Building & CI/CD

Plume is fully configured with automated GitHub Actions workflows (`.github/workflows/build-apk.yml`) supporting custom offline signing keys (`OFFLINE_KEYSTORE_BASE64`, `OFFLINE_KEYSTORE_PASSWORD`, `OFFLINE_KEY_ALIAS`, `OFFLINE_KEY_PASSWORD`).

## Plume Web

La [version Web](web/README.md) reprend les écrans Android avec un stockage local et un import TXT/Markdown.

## Vérifier la synchronisation Android

Compiler avec `bash gradlew :app:testDebugUnitTest :app:assembleDebug`.
Pour tester la migration Room, installer une APK issue de la version précédente, créer des
notes et un historique, puis mettre à jour avec une APK signée par la même clé.
Vérifier que les notes, la corbeille et l’historique sont encore accessibles.

### SAF et kDrive

1. Dans les paramètres de Plume, sélectionner un dossier kDrive dédié aux essais via
   « Dossier synchronisé (SAF) ».
2. Créer et synchroniser une note. Noter le nom du fichier et le nombre de notes.
3. Modifier le fichier depuis kDrive sur ordinateur. Après propagation, synchroniser deux fois.
   Vérifier le texte dans la note d’origine, le nombre de notes et le nom du fichier.
4. Modifier les deux versions avant synchronisation. Vérifier le conflit signalé et la présence
   des deux contenus dans Plume et kDrive. Ouvrir « Conflits SAF » dans les paramètres,
   comparer les deux versions puis choisir la version locale, la version distante,
   la fusion manuelle ou la conservation des deux. Dans ce dernier cas, la version
   locale devient une nouvelle note envoyée lors de la prochaine synchronisation.
5. Couper la connexion pendant une synchronisation, relancer Plume puis rétablir la connexion.
   Vérifier la reprise et l’absence de doublon.
6. Renommer le fichier dans kDrive. Vérifier que Plume conserve l’identité lorsque le
   fournisseur conserve l’identifiant du document. Si l’identité ne peut être établie,
   rétablir le nom d’origine avant de reprendre l’essai.

7. Supprimer une note dans Plume après avoir modifié son fichier dans kDrive. Vérifier
   que Plume conserve le fichier et propose de restaurer la version distante ou de
   confirmer la suppression de la version affichée.
8. Supprimer un fichier dans kDrive, puis confirmer son absence dans « Conflits SAF ».
   Restaurer la note depuis la corbeille et vérifier qu’un seul fichier apparaît.
9. Ajouter du gras à une note simple déjà synchronisée en TXT. Après synchronisation,
   vérifier que le fichier Markdown contient le texte formaté et que Plume garde
   l’éditeur visuel. Si les deux extensions sont présentes après une interruption,
   relancer la synchronisation pour terminer la migration.

Pour Nextcloud, utiliser l’URL WebDAV indiquée dans les paramètres de fichiers du compte
et un mot de passe d’application. Tester sur une collection dédiée. Vérifier qu’une
modification concurrente renvoie une erreur de précondition et préserve le fichier distant.

### Configuration Google Cloud

1. Sélectionner le projet qui porte les clients OAuth Plume. Dans **API et services →
   Bibliothèque**, activer **Google Drive API**.
2. Dans **Google Auth Platform → Clients**, vérifier le client de type **Android** pour le
   package `com.aistudio.plume.vkmrqp`. Ajouter un client pour chaque certificat servant
   à signer une variante testée. Utiliser le SHA-1 de l’APK installée. Pour un build local,
   exécuter `bash gradlew :app:signingReport`. Pour une APK signée par Google Play, utiliser
   le certificat de signature de l’application affiché dans Play Console.
3. Vérifier le client de type **Application Web** du même projet. Dans
   `app/src/main/res/values/strings.xml`, `google_web_client_id` doit correspondre à son
   ID public. Le flux Credential Manager utilise cet ID pour la sélection du compte.
4. Dans **Google Auth Platform → Audience**, si l’application est externe et en mode test,
   ajouter le compte utilisé sur Android aux utilisateurs de test. Vérifier dans **Data
   Access** que l’application demande l’accès Drive `https://www.googleapis.com/auth/drive.file`.
5. Installer l’APK qui correspond au certificat configuré. Connecter Drive dans Plume, accepter
   l’autorisation, lancer une première synchronisation, puis vérifier un passage automatique
   après avoir quitté l’application. Révoquer ensuite l’accès depuis le compte Google de test
   et vérifier que Plume demande de reconnecter le compte.

[Configuration des identifiants OAuth Google](https://developers.google.com/workspace/guides/create-credentials)

---

## 📄 License

Open-source and designed for personal productivity and data sovereignty.
