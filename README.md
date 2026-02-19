# Finora

Finora est une application d'intelligence financière personnelle pour Android, conçue pour être hors-ligne, privée et performante.

## Architecture

L'application suit les principes de la **Clean Architecture** :
- **Domain** : Modèles de données, interfaces de dépôt et cas d'utilisation.
- **Data** : Implémentation des dépôts (Room, DataStore).
- **Presentation** : Jetpack Compose (MVVM).

## Technologies

- **Kotlin** 2.1.0
- **Jetpack Compose** (Material 3)
- **Hilt** (Injection de dépendance)
- **Room** (Base de données locale)
- **DataStore** (Préférences locales)
- **Navigation Compose** (Type-safe avec Kotlin Serialization)
- **Coroutines & Flow**

## Configuration

L'application utilise le **Version Catalog** (`libs.versions.toml`) pour la gestion des dépendances.

## Fonctionnalités

- Configuration initiale (Onboarding)
- Tableau de bord KPI (Solde, Épargne, Runway)
- Gestion des transactions (Revenus et Dépenses)
- Forecasting à 90 jours (À venir)
- Analyse des tendances (À venir)
