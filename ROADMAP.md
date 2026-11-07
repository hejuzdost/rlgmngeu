# RLGMNG.eu – Roadmapa: finální touch

Obsahově je server skoro hotový. Zbývá **opravit chyby, sjednotit vzhled a doladit detaily**,
aby server působil jako hotový produkt. Práce je rozdělená do fází, které jdou po sobě.

Značky: 🔴 nutné před otevřením · 🟡 důležité · 🟢 když zbude čas · ❓ potřebuju od tebe

Hotové a ověřené ve hře (25. 10. 2026): celý hub, minihry, levely, VIP, kasino, zvuky,
Duels, Hall of Fame v hradě, nový kompas a hlavy s vlajkami.

---

## Fáze 1 – Opravy a první dojem ✅ hotovo, čeká na ověření ve hře

- [x] 🟡 Pillars: při plném inventáři se předměty sypou na zem → upozornění místo ztráty předmětu.
- [x] 🟡 Pillars Dvojskok: po odpojení nebo smrti uprostřed skoku nesmí zůstat povolené létání.
- [x] 🟢 Napevno dvojjazyčné texty („Merry Christmas • Veselé Vánoce“…) převést do překladů.
- [x] 🟢 Varování při kompilaci (`RETAIN_PASSENGERS` u kolotoče a sedadel) – přepsat.
- [x] 🔴 **První připojení**: uvítací titulek, krátký návod v chatu (kompas, `/help`, Discord), zvuk.
- [x] 🟡 Hologram u spawnu: hráči online a běžící event (např. víkendový x2 boost).

## Fáze 2 – Jednotné rozhraní ✅ (zbývá ověřit titulky her)

- [x] 🟡 Všechna menu mají kreslený panel RLGMNG; kompas předělaný, vlajky jako hlavy.
- [x] 🟡 Scoreboardy her: datum a mapa nahoře, odpočet, statistiky, adresa dole – jednotné.
- [x] 🟡 Tab list: logo, počet hráčů v dané hře, Discord, řazení podle ranku.
- [x] 🟡 Chat: `[vlajka] [rank] [level] Jméno » zpráva`, uvítání sjednocené do jednoho bloku s BETA.
- [ ] 🟢 Titulky na začátku a konci her v jednotném stylu (pixelové písmo + barva hry).
- [x] 🟡 Resource pack povinný (vyhodí i tiché odmítnutí), nový text v okně stažení.
- [x] 🟡 MOTD: aktuální hry + BETA; ikona s logem.

## Fáze 3 – Hub a značka *(potřebuju podklady ❓)*

- [x] 🔴 Liščí socha na bráně → velký štít s „R“ z loga (3D model nad bannerem).
- [x] 🟢 Nápis „HUB“ na střeše hradu → „RLGMNG“ (provede se jednou při startu – ověřit).
- [ ] 🟢 **Bannery jako na Gomme** – odloženo, až bude jasné, co na ně psát.
- [x] 🟡 NPC na spawnu sjednocená: název pixelovým písmem (i s háčky a čárkami) + jeden řádek. 3D nápisy nejsou potřeba.
- [ ] 🟡 Ambience v hubu: světlušky, vlnky u vody, zvuky moře.
- [x] 🟡 Staré lobby smazáno (záloha `tools/backups/old-lobby-20261025.zip`), datapack očištěn.
- [x] 🟡 Pravidla: `/pravidla` (`/rules`) a nová stránka v `/help`.
- [x] 🟡 Herní čekárna: nové lobby (Free Lobby), NPC na stojáncích podle hry, statistiky a TOP 5, štít s R.
- [x] 🟡 Nekonečný parkour v čekárně (až 20 hráčů, žebříček, 1 coin za skok).
- [x] 🟡 Do her jen z lobby – herní příkazy pro hráče vypnuté.
- [x] 🟡 Bedny: rarita RELIC, 11 klecí (Pillars), 12 znaků za jménem, VIP na 1–7 dní.
- [ ] 🟢 Easter eggy (poklad na pirátské lodi) a parkour v hubu se žebříčkem.

## Fáze 4 – Mapy, výkon a stabilita

- [ ] 🟡 Projít každou mapu očima: BedWars ×3, Murder Mystery ×2, The Bridge ×3, Pillars ×2, Build Battle.
- [ ] 🔴 **Paměť a TPS** při 10–20 hráčích (každá kopie minihry má vlastní světy).
- [x] 🔴 Zálohy: každý den ve 4:00 do `redline-server/backups`, drží se poslední 3.
- [ ] 🟢 Denní restart (5:00 po záloze) s odpočtem v chatu.
- [ ] 🟢 Pillars: víc dekorace a třetí mapa.

## Fáze 5 – Playtest a spuštění

1. **Sám, 30 minut** – projít fáze 1–3, chyby přes `/bug`.
2. **Se 2–3 kamarády, hodina** – každá minihra aspoň jednou.
3. Opravy všeho z `/bugs`.
4. **Uzavřený test** pro pár lidí z Discordu na týden – anticheat (falešné poplachy) a ekonomika (`/baltop`).
5. Spuštění. Prodej VIP (Tebex) až to budeš chtít řešit.

---

## Co potřebuju od tebe ❓

- **Novinky na banner** – až budeš vědět, co tam napsat.
