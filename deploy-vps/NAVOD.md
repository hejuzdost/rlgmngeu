# Jak přesunout server na VPS

**VPS** je počítač v datacentru, který jsi si pronajal na crew.sk. Poběží na něm server místo
tvého PC, takže bude zapnutý pořád, i když ty máš PC vypnuté.

Všechno udělá jeden soubor. Ty jen klikáš a dvakrát píšeš heslo.

---

## Přesun (jednou, asi 10 minut)

### 1. Vypni server na svém PC
Do černého okna serveru napiš `stop` a zmáčkni **Enter**. Počkej, až se okno zavře
nebo napíše „Press any key“.

### 2. Spusť přesun
Ve složce `C:\Users\domin\Desktop\mc` najdi soubor **`PRESUN-NA-VPS.bat`** a **dvakrát na něj klikni**.
Otevře se modré nebo černé okno. **Nezavírej ho**, dokud nenapíše HOTOVO.

### 3. Dvakrát se tě zeptá na heslo

**Poprvé** napíše žlutě „napiš HESLO OD VPS“:
- Napiš heslo z crew.sk (to, co bylo u „Heslo“) a zmáčkni **Enter**.
- ⚠️ **Při psaní hesla se nic neukazuje.** Žádné hvězdičky, nic. To je normální, ono se to píše.
- Zkopírované heslo vložíš **pravým tlačítkem myši** do okna (Ctrl+V tam nemusí fungovat).

**Pak se zeptá, jestli chceš změnit heslo.** Napiš `a` a **Enter**.
- Napiš nové heslo, **Enter**, a znovu to samé, **Enter**. Zase se nic neukazuje.
- Nové heslo si **zapiš na papír**. Normálně ho potřebovat nebudeš.

Pak už se na nic neptá, jen pracuje. Může to trvat pár minut. Barevně píše, co zrovna dělá.

### 4. Hotovo
Když napíše zeleně **HOTOVO**, počkej minutu a v Minecraftu se připoj na **`play.rlgmng.eu`**.
Musí se stáhnout grafika serveru (resource pack), jinak napiš Claudovi.

---

## Potom

| Chci... | Udělám |
|---|---|
| Nahrát nový plugin od Clauda | Dvojklik na **`NAHRAT-PLUGIN-NA-VPS.bat`**. Projeví se po restartu serveru (`/restart` ve hře nebo tlačítko v `/admin`). |
| Vidět konzoli serveru | Dvojklik na **`KONZOLE-VPS.bat`**. Příkazy píšeš jako dřív. |
| Odejít z konzole | **Ctrl+B**, pustit, pak **D**. Server běží dál. |

⚠️ V konzoli **nemačkej Ctrl+C**, to server natvrdo vypne. Když ho chceš vypnout, napiš `stop`.

### Důležité
- **Server na PC už nezapínej.** Běžel by Discord bot dvakrát.
- Složku `redline-server` na PC **nemaž**. Claude ji potřebuje, když dělá plugin.
- Program playit.gg můžeš vypnout, už není potřeba.
- Adresa serveru pro hráče je `play.rlgmng.eu` (Discord a hra ji už ukazují samy).

---

## Když se něco pokazí

| Okno napíše | Co to znamená | Co udělat |
|---|---|---|
| `Permission denied` | Špatné heslo | Spusť `PRESUN-NA-VPS.bat` znovu a dej pozor na mezery na začátku a na konci hesla |
| `Connection timed out` nebo `refused` | VPS se nedá zastihnout | Zkontroluj na crew.sk, že VPS běží (je zapnutá), a zkus to za pár minut |
| `Passwords do not match` | Dvě nová hesla nebyla stejná | Spusť znovu, napiš `a` a zkus to pečlivěji |
| `ufw is not available` | Firewall se nedal nastavit | Nevadí, pokračuje dál. Kdyby se pak nešlo připojit, napiš Claudovi |
| Cokoliv červeně jako CHYBA | Něco nevyšlo | Spusť `PRESUN-NA-VPS.bat` znovu. Když to nepomůže, udělej snímek obrazovky a pošli ho Claudovi |

Spustit přesun znovu je vždycky bezpečné. Nic se tím nerozbije, jen se kroky udělají znovu.
