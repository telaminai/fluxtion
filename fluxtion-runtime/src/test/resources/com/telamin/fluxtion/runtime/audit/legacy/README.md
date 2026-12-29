# Files written by runtime 1.1.5

`values.flxa` was written by `AuditValueCases.main` (test sources) running on the 1.1.5 runtime, with a
counting clock so it is reproducible. The other files are what the 1.1.5 code produced from it:

| file | produced by |
|---|---|
| `values.reader.txt` | `AuditValueCases.readerView`: every `BinaryLogReader` callback, with raw tags and bits |
| `values.tool.txt` | `AuditLogTool <file>` |
| `values.stats.txt` | `AuditLogTool --stats --sink null <file>` |
| `values.text-record.txt` | the same calls written to the text `LogRecord` |

`LegacyAuditFileTest` requires the current reader and tool to produce these outputs byte for byte. Do not
regenerate them with a later runtime: they are the record of how a file already in the field reads.
