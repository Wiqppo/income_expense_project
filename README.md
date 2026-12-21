# Flexible Income & Expense Template Parser

A Java program that reads messy money messages (bank SMS, receipts, notes) from a text file, finds the amount, currency, type and description in any word order, converts everything to Kyrgyz som (KGS) and writes a clean financial report to an output file.

**Author:** Erjan Aralbaev, group SCA-25 A, IT & Business College Ala-Too

- **Presentation:** [link to slides](https://docs.google.com/presentation/d/1QdAGfggk7yvcEHyEHgutvy-QDKnf1PNGYadq-iEzIuY/edit?usp=sharing)
- **Video:** [link to video](https://drive.google.com/file/d/1uQ4kKlCkR5JgPxhybXyjEhLMBgJ7v15q/view?usp=drivesdk)

---

## Overview

**Input** (`input.txt`):

```
Received +1500 USD salary from TechCorp
Coffee -4.50$
Transfer 100
```

**Output** (`output.txt`):

```
1. [INCOME]  | Amount: 1500.00 USD (130,500.00 KGS) | Note: salary from TechCorp
2. [EXPENSE] | Amount:    4.50 USD (    391.50 KGS) | Note: Coffee
3. [UNKNOWN] | Amount:  100.00 ??? (    INVALID  ) | Note: Transfer [Warning: Missing currency & type]
```

### Features

| Feature | Example |
|---|---|
| Any word order | `Paid $50 lunch` and `Lunch 50 USD paid` give the same result |
| Currency symbols and codes | `$`, `€`, `₽`, `с.`, `сом`, `som`, `USD`, `EUR`, `RUB`, `KGS` |
| Currency attached to the number | `-4.50$`, `8500с.`, `+€30` |
| Number formats | `4.50`, `4,50`, `1,500` |
| Income / expense | by the sign `+` / `-` or by keywords (`salary`, `received` / `paid`, `spent`) |
| No description | `+500 USD` → `Uncategorized` |
| No type | `[UNKNOWN]` with a warning |
| Missing or broken amount / currency | a warning in the report, the program does not crash |
| Custom templates (bonus) | `#TEMPLATE: [TYPE] [AMOUNT] [CURRENCY] - [NOTE]` |

Exchange rates (1 unit in KGS): USD = 87, EUR = 95, RUB = 1.1.

---

## How to run

```bash
javac -encoding UTF-8 -d out src/*.java
java -cp out Main input.txt output.txt    # parse a file
java -cp out TestRunner tests             # run all tests
```

In IntelliJ IDEA: put `input.txt` in the project root (not in `src`) and run `Main`, then run `TestRunner`.

---

## Design

The program is one class, `Main`, with 22 small functions. Every line goes through three stages: **read → parse → report**.

```
input.txt → main → parseAll → parseLine ─┬─ template matches → fromTemplate ─┐
                                          └─ no template     → fromText     ─┴→ finish → buildReport → output.txt
```

| Function | What it does |
|---|---|
| `main` | reads `input.txt` in UTF-8, writes `output.txt` |
| `parseAll` | goes line by line, saves templates, skips comments |
| `parseLine` | uses a template if one matches, otherwise `fromText` |
| `compileTemplate` | turns `[TYPE] [AMOUNT] [CURRENCY] - [NOTE]` into a regex |
| `literal` | makes the fixed text between placeholders safe for the regex |
| `group` | reads a named part of the match, `null` if it doesn't exist |
| `fromTemplate` | builds a transaction from template parts |
| `fromText` | the main parser: amount → currency → type → note |
| `findAmount` | finds the word that is the amount |
| `isAffix` | checks the text around the number (currency or punctuation only) |
| `readAmount` | reads sign, number and attached currency from one word |
| `parseNumber` | `1,500` → 1500, `4,50` → 4.5, `12.3.4` → invalid |
| `detectCurrency` | `$` → USD, `сом` → KGS, … |
| `takeCurrency` | finds the currency as a separate word, next to the amount first |
| `classify` | INCOME / EXPENSE / UNKNOWN by keywords |
| `clean` | lowercase, no punctuation, for comparing words |
| `buildNote` | the words that are left become the description |
| `finish` | `Uncategorized`, warnings, conversion to KGS |
| `buildReport` | the whole report with the summary |
| `formatLine` | one line of the report |
| `total` | sum of one type (lines with warnings are not counted) |
| `money` | `130500` → `130,500.00` |

---

## Algorithms and data structures

- **HashMap** `CURRENCIES`: every way of writing a currency → its code (`$`, `usd`, `dollar` → `USD`). Lookup is O(1).
- **Map** `RATES`: currency code → rate to KGS. Conversion = amount × rate.
- **Set** keyword lists `INCOME`, `EXPENSE`, `VERBS`, `FILLERS`: fast `contains()` check.
- **ArrayList** of words: the line is split by spaces, and the amount and currency words are **removed** from the list when found. The words left are the description. Because the whole list is searched, word order doesn't matter.
- **Regular expression** `AMOUNT` splits one word into sign, prefix, number and suffix, so `-4.50$` gives `-`, `4.50`, `$`.
- **Templates**: each placeholder becomes a named regex group, for example `(?<amount>…)`.
- **Classification:** the sign has priority. Without a sign, keywords decide. No keywords, or both kinds → `UNKNOWN`.
- **Report:** `String.format` with fixed widths makes the columns line up.

---

## Tests

12 test cases, each with an input file and an expected output file in `tests/`.

| # | What it checks |
|---|---|
| 01 | the example from the assignment (matches the expected output exactly) |
| 02 | any word order: `Paid $50 lunch`, `Lunch 50 USD paid`, `USD 20 taxi spent` |
| 03 | currency attached to the number: `-4.50$`, `8500с.`, `+€30`, `100₽`, `250сом` |
| 04 | income keywords: salary, bonus, received, refund, cashback |
| 05 | expense keywords: bought, spent, paid, bill, fee |
| 06 | no description → `Uncategorized` |
| 07 | no type, or both income and expense words → `[UNKNOWN]` |
| 08 | missing or broken amount and currency → warnings, no crash |
| 09 | two custom templates mixed with normal lines |
| 10 | empty file |
| 11 | number formats `1,500`, `4,50`, upper and lower case, extra spaces |
| 12 | Cyrillic: `сом`, `с.`, `руб`, and the word `с` inside a description |

Run: `java -cp out TestRunner tests` → `Passed 12 of 12 tests`.

---

## Screenshots

**Input file**

![Input](screenshots/input.png)

**Program output**

![Report](screenshots/report.png)

**Test results**

![Tests](screenshots/tests.png)

---

## Challenges

- **Currency glued to the number** (`-4.50$`, `8500с.`): splitting by spaces was not enough, so one regex splits each word into sign, prefix, number and suffix.
- **The comma:** `1,500` and `4,50` look alike but mean different things. They are told apart by the number of digits after the comma.
- **The Cyrillic letter `с`:** it is both the som symbol and the Russian word "with", so it counts as a currency only right next to a number.
- **Description quality:** removing every keyword would also delete `salary` or `Bonus`, so only action verbs are removed.
- **Encoding:** Cyrillic symbols broke on Windows until reading and writing were switched to UTF-8.

## Possible improvements

- Load exchange rates from the internet instead of fixed values.
- Support numbers with spaces, like `2 500`.
- Detect dates and make a report by month.
- Find categories automatically (food, transport, bills).
- A simple graphical interface.
