import Foundation
import CoreFoundation

/// Small JSON helpers shared by the Swift sync core. All documents are plain
/// `[String: Any]` / `[Any]` trees from JSONSerialization, like the Kotlin
/// org.json trees on Android and desktop.
enum SyncJSON {
    static func parse(_ text: String) -> [String: Any]? {
        guard let data = text.data(using: .utf8) else { return nil }
        return (try? JSONSerialization.jsonObject(with: data)) as? [String: Any]
    }

    static func parse(data: Data) -> [String: Any]? {
        (try? JSONSerialization.jsonObject(with: data)) as? [String: Any]
    }

    static func serialize(_ value: Any) -> String {
        canonical(value)
    }

    static func data(_ value: Any?) -> Data? {
        guard let value else { return nil }
        if JSONSerialization.isValidJSONObject(value) {
            return canonical(value).data(using: .utf8)
        }
        return nil
    }

    static func canonical(_ value: Any?) -> String {
        var out = ""
        write(&out, value)
        return out
    }

    private static func write(_ out: inout String, _ value: Any?) {
        guard let value else {
            out += "null"
            return
        }
        if value is NSNull {
            out += "null"
            return
        }
        if let dict = value as? [String: Any] {
            out += "{"
            let keys = dict.keys.sorted()
            for (i, key) in keys.enumerated() {
                if i > 0 { out += "," }
                writeString(&out, key)
                out += ":"
                write(&out, dict[key])
            }
            out += "}"
            return
        }
        if let array = value as? [Any] {
            out += "["
            for (i, item) in array.enumerated() {
                if i > 0 { out += "," }
                write(&out, item)
            }
            out += "]"
            return
        }
        if let string = value as? String {
            writeString(&out, string)
            return
        }
        if let number = value as? NSNumber {
            if CFGetTypeID(number) == CFBooleanGetTypeID() {
                out += number.boolValue ? "true" : "false"
            } else if CFNumberIsFloatType(number) {
                let d = number.doubleValue
                if d.isFinite && d == d.rounded() && abs(d) < 9_007_199_254_740_992.0 {
                    out += String(Int64(d))
                } else if d.isFinite {
                    var s = String(format: "%.17g", d)
                    if s.contains("e") || s.contains("E") {
                        s = String(format: "%.15f", d)
                        while s.contains(".") && (s.hasSuffix("0") || s.hasSuffix(".")) {
                            if s.hasSuffix(".") { s.removeLast(); break }
                            s.removeLast()
                        }
                    }
                    out += s
                } else {
                    out += "0"
                }
            } else {
                out += String(number.int64Value)
            }
            return
        }
        if let bool = value as? Bool {
            out += bool ? "true" : "false"
            return
        }
        if let int = value as? Int {
            out += String(int)
            return
        }
        if let double = value as? Double {
            write(&out, NSNumber(value: double))
            return
        }
        writeString(&out, String(describing: value))
    }

    private static func writeString(_ out: inout String, _ string: String) {
        out += "\""
        for scalar in string.unicodeScalars {
            switch scalar {
            case "\"": out += "\\\""
            case "\\": out += "\\\\"
            case "\n": out += "\\n"
            case "\r": out += "\\r"
            case "\t": out += "\\t"
            case "\u{08}": out += "\\b"
            case "\u{0C}": out += "\\f"
            default:
                if scalar.value < 0x20 {
                    out += String(format: "\\u%04x", scalar.value)
                } else {
                    out.unicodeScalars.append(scalar)
                }
            }
        }
        out += "\""
    }

    static func isNull(_ value: Any?) -> Bool {
        value == nil || value is NSNull
    }

    static func equals(_ a: Any?, _ b: Any?) -> Bool {
        if isNull(a) && isNull(b) { return true }
        if isNull(a) || isNull(b) { return false }
        return canonical(a) == canonical(b)
    }

    static func object(_ value: Any?) -> [String: Any]? {
        value as? [String: Any]
    }

    static func array(_ value: Any?) -> [Any]? {
        value as? [Any]
    }

    static func string(_ value: Any?) -> String? {
        value as? String
    }

    static func bool(_ value: Any?, default fallback: Bool = false) -> Bool {
        guard let value, !(value is NSNull) else { return fallback }
        if let b = value as? Bool { return b }
        if let n = value as? NSNumber { return n.boolValue }
        if let s = value as? String { return s == "true" || s == "1" }
        return fallback
    }

    static func int(_ value: Any?, default fallback: Int = 0) -> Int {
        guard let value, !(value is NSNull) else { return fallback }
        if let i = value as? Int { return i }
        if let n = value as? NSNumber { return n.intValue }
        if let d = value as? Double { return Int(d) }
        if let s = value as? String { return Int(s) ?? fallback }
        return fallback
    }

    static func int64(_ value: Any?, default fallback: Int64 = 0) -> Int64 {
        guard let value, !(value is NSNull) else { return fallback }
        if let i = value as? Int64 { return i }
        if let i = value as? Int { return Int64(i) }
        if let n = value as? NSNumber { return n.int64Value }
        if let d = value as? Double { return Int64(d) }
        if let s = value as? String { return Int64(s) ?? fallback }
        return fallback
    }

    static func double(_ value: Any?, default fallback: Double = 0) -> Double {
        guard let value, !(value is NSNull) else { return fallback }
        if let d = value as? Double { return d }
        if let n = value as? NSNumber { return n.doubleValue }
        if let i = value as? Int { return Double(i) }
        if let s = value as? String { return Double(s) ?? fallback }
        return fallback
    }

    static func deepCopy(_ value: Any?) -> Any? {
        guard let value, !(value is NSNull) else { return nil }
        if let dict = value as? [String: Any] {
            var out: [String: Any] = [:]
            for (k, v) in dict { out[k] = deepCopy(v) ?? NSNull() }
            return out
        }
        if let array = value as? [Any] {
            return array.map { deepCopy($0) ?? NSNull() }
        }
        return value
    }
}
