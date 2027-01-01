# java-csvjson

Convert CSV to JSON from the command line, written in Java (21+) with no
dependencies. Streaming conversion, so memory use stays flat on large
files. Delimiter auto-detection, RFC 4180 quoting, type inference that
keeps codes like `007` as strings, pretty/NDJSON output and column
selection.

## Build

```sh
git clone https://github.com/tunnabri-ops/java-csvjson
cd java-csvjson
./build.sh
java -jar csvjson.jar --help
```

`build.sh` compiles the sources and packages `csvjson.jar`. Without the
script:

```sh
javac -d out $(find src/main/java -name '*.java')
java -cp out csvjson.Main people.csv
```

## Usage

```sh
csvjson people.csv
csvjson --pretty people.csv
csvjson --pretty --indent 4 people.csv
csvjson --columns name,age people.csv
csvjson --rename name=full_name people.csv
csvjson --ndjson data.csv > data.jsonl
cat data.tsv | csvjson              # delimiter auto-detected
csvjson --skip 10 --limit 100 big.csv
csvjson -o out.json people.csv
```

Example:

```sh
$ cat people.csv
name,age,city,active
Rahman,30,Dhaka,true
Ayesha,25,Chattogram,false

$ csvjson --pretty people.csv
csvjson --pretty --indent 4 people.csv
[
  {
    "name": "Rahman",
    "age": 30,
    "city": "Dhaka",
    "active": true
  },
  ...
]
```

## Type inference

| Cell | JSON |
|---|---|
| *(empty)*, or `--null-value` marker | `null` |
| `true` / `false` (any case) | boolean |
| `42`, `-1.50`, `1e6` | number (original text preserved) |
| `007`, `0123456789` | string (leading zero = code, not quantity) |
| anything else | string |

Use `--no-infer` to keep every value a string.

## Flags

| Flag | Meaning |
|---|---|
| `-o, --output FILE` | write to a file |
| `-d, --delimiter C` | delimiter (default auto-detect `,` `;` tab `\|`) |
| `--no-header` | first row is data; keys `col1`, `col2`, ... |
| `--pretty` | pretty-print |
| `--indent N` | spaces per indent level with `--pretty` (0-8, default 2) |
| `--ndjson` | one JSON object per line |
| `--no-infer` | all values stay strings |
| `--columns A,B` | only these columns |
| `--rename A=B` | rename output key `A` to `B` (repeatable) |
| `--skip N` / `--limit N` | row window |
| `--null-value S` | cells equal to S become `null` |
| `--stats` | row/column counts to stderr |
| `--keys` | print column names as a JSON array and exit |
| `--empty-string` | keep empty cells as `""` instead of `null` |

Duplicate or blank headers are renamed (`a`, `a_2`, `col3`) so no column
is silently dropped. Short rows are padded with `null`.

## Tests

```sh
./build.sh
java -cp out csvjson.CsvJsonTest
```

## License

MIT
