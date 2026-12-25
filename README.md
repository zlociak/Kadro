<div align="center">

<img src="src/main/res/drawable/ic.xml" width="100" height="100" alt="Kadro" />

<h1>Kadro</h1>

<p><strong>Minimalistyczny downloader TikTok dla Androida w stylu Material Design 3.</strong><br/>
Bez reklam. Bez trackerów. Bez pośredników.</p>

<p>
  <a href="https://github.com/zlociak/Kadro/releases/latest">
    <img src="https://img.shields.io/github/v/release/zlociak/Kadro?style=for-the-badge&color=6750A4&label=Wersja" alt="Latest Release" />
  </a>
  <a href="https://github.com/zlociak/Kadro/actions">
    <img src="https://img.shields.io/github/actions/workflow/status/zlociak/Kadro/apk.yml?style=for-the-badge&color=1E8E3E&label=Build" alt="Build Status" />
  </a>
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/Licencja-MIT-49454F?style=for-the-badge" alt="License MIT" />
  </a>
</p>

<h3>
  <a href="https://github.com/zlociak/Kadro/releases/latest">⬇️ Pobierz najnowszy APK</a>
  &nbsp;•&nbsp;
  <a href="#-jak-używać">🚀 Jak używać</a>
  &nbsp;•&nbsp;
  <a href="#-prywatność">🔒 Prywatność</a>
</h3>

</div>

---

## ✨ Najważniejsze funkcje

<table>
  <tr>
    <td width="50%">
      <strong>🔗 Udostępnij lub wklej</strong><br/>
      Wyślij link prosto z TikToka do Kadro albo wklej go ręcznie w aplikacji.
    </td>
    <td width="50%">
      <strong>👀 Podgląd przed pobraniem</strong><br/>
      Zobacz okładkę i opis materiału, zanim zapiszesz go na telefonie.
    </td>
  </tr>
  <tr>
    <td>
      <strong>🎬 Wideo, audio i slajdy</strong><br/>
      Zapisuj jako <code>MP4</code> (z wyborem jakości), <code>MP3</code> albo pojedyncze zdjęcia z pokazów slajdów.
    </td>
    <td>
      <strong>📊 Postęp na żywo</strong><br/>
      Śledź procent pobierania, rozmiar pliku i szacowany pozostały czas.
    </td>
  </tr>
  <tr>
    <td>
      <strong>📂 Szybkie akcje po pobraniu</strong><br/>
      Otwórz plik, przejdź do <em>Files by Google</em>, udostępnij lub skopiuj opis jednym dotknięciem.
    </td>
    <td>
      <strong>🕘 Historia i Wi-Fi</strong><br/>
      Zarządzaj wcześniejszymi pobraniami i opcjonalnie pobieraj tylko przez Wi-Fi.
    </td>
  </tr>
</table>

---

## 🎨 Personalizacja

* **Motywy:** systemowy, jasny oraz ciemny
* **Kolory akcentu:** dynamiczne kolory Material You (Android 12+)
* **Ikony aplikacji:** 3 warianty ikony launchera do wyboru
* **Interfejs:** układ kompaktowy oraz opcjonalne animacje

---

## 🚀 Jak używać

1. Pobierz `Kadro.apk` z zakładki [**Releases**](https://github.com/zlociak/Kadro/releases/latest) i zainstaluj aplikację *(w razie potrzeby zezwól na instalację z tego źródła)*.
2. W TikToku kliknij **Udostępnij → Kadro** *(lub skopiuj link i wklej go w aplikacji)*.
3. Wybierz format (**MP4 / MP3**) oraz jakość, a następnie kliknij **Pobierz**.

> 📁 **Lokalizacja plików:** domyślnie `Download/Kadro`. Po włączeniu opcji zapisywania do galerii pliki trafiają do podfolderu `Kadro` w katalogach `Movies`, `Music` lub `Pictures`.

---

## 🔒 Prywatność

Kadro **nie zawiera reklam ani analityki**. Aplikacja łączy się wyłącznie z TikTokiem (w celu pobrania multimediów) oraz z GitHubem (sprawdzanie aktualizacji — automatyczne sprawdzanie jest domyślnie wyłączone).

---

<details>
<summary><strong>🌍 Obsługiwane języki</strong></summary>

<br/>

| Status | Języki |
| :--- | :--- |
| ✅ **Kompletne / prawie kompletne** | Angielski (`en`), Polski (`pl`), Ukraiński (`uk`) |
| 🟡 **Częściowo przetłumaczone** | Niemiecki (`de`), Hiszpański (`es`), Francuski (`fr`), Włoski (`it`), Portugalski (`pt`), Niderlandzki (`nl`), Turecki (`tr`) |
| ⏳ **Do wyboru (fallback na EN)** | Rosyjski (`ru`), Czeski (`cs`), Japoński (`ja`), Chiński (`zh`), Hindi (`hi`) |

Chcesz pomóc w tłumaczeniu? Śmiało otwórz Pull Request ze zmianami w `src/main/res/values-*/strings.xml`.

</details>

<details>
<summary><strong>🛠️ Budowanie projektu i bezpieczeństwo podpisu</strong></summary>

<br/>

* Każdy `push` uruchamia workflow GitHub Actions (`.github/workflows/apk.yml`), który automatycznie buduje i publikuje nowy plik `Kadro.apk`.
* Pakiet źródłowy: `pl.pobieracz` (`MainActivity.java`, `Tt.java`).
* Plik `kadro.keystore` jest celowo publiczny, aby kolejne wersje mogły się bezproblemowo aktualizować. **Instaluj APK wyłącznie z oficjalnych Releases tego repozytorium.**

</details>

<details>
<summary><strong>⚠️ Informacja prawna</strong></summary>

<br/>

Kadro nie jest powiązane z firmą TikTok ani przez nią wspierane. Ze względu na częste zmiany po stronie serwisu pobieranie może okresowo przestać działać do czasu aktualizacji aplikacji. Korzystaj z pobranych treści wyłącznie na własny użytek, szanując prawa twórców oraz regulamin platformy.

</details>

---

<div align="center">
  <sub>Projekt udostępniany na licencji <a href="LICENSE">MIT</a> • Tworzony przez <strong>zlociak</strong> z pomocą narzędzi AI</sub>
</div>
