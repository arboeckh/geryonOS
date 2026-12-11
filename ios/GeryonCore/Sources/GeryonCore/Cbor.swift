import Foundation

/// The little of CBOR that FIDO2 needs: integers, byte and text strings, arrays, maps, booleans and
/// null. Maps keep their order, and are written in CTAP2's canonical order (shorter encoded key
/// first, then byte by byte), which security keys insist on. A port of Android's key/Cbor.kt.
indirect enum CBOR: Hashable, Sendable {
    case int(Int64)
    case bytes(Data)
    case text(String)
    case array([CBOR])
    case map([Entry])
    case bool(Bool)
    case null

    struct Entry: Hashable, Sendable {
        var key: CBOR
        var value: CBOR
    }

    struct Malformed: Error, CustomStringConvertible {
        var description: String
    }

    /// The value under `key`, if this is a map that has one.
    subscript(key: CBOR) -> CBOR? {
        guard case .map(let entries) = self else { return nil }
        return entries.first { $0.key == key }?.value
    }

    var int: Int64? { if case .int(let n) = self { n } else { nil } }
    var bytes: Data? { if case .bytes(let b) = self { b } else { nil } }
    var text: String? { if case .text(let s) = self { s } else { nil } }
    var array: [CBOR]? { if case .array(let a) = self { a } else { nil } }
    var bool: Bool? { if case .bool(let b) = self { b } else { nil } }
    var keys: [CBOR] { if case .map(let entries) = self { entries.map(\.key) } else { [] } }

    // MARK: Writing

    func encoded() -> Data {
        var out = [UInt8]()
        write(into: &out)
        return Data(out)
    }

    private func write(into out: inout [UInt8]) {
        switch self {
        case .null: out.append(0xF6)
        case .bool(let b): out.append(b ? 0xF5 : 0xF4)
        case .int(let n):
            if n >= 0 { Self.head(&out, 0, UInt64(n)) } else { Self.head(&out, 1, UInt64(-1 - n)) }
        case .bytes(let b):
            Self.head(&out, 2, UInt64(b.count))
            out.append(contentsOf: b)
        case .text(let s):
            let utf8 = Array(s.utf8)
            Self.head(&out, 3, UInt64(utf8.count))
            out.append(contentsOf: utf8)
        case .array(let items):
            Self.head(&out, 4, UInt64(items.count))
            for item in items { item.write(into: &out) }
        case .map(let entries):
            Self.head(&out, 5, UInt64(entries.count))
            let sorted = entries
                .map { (key: Array($0.key.encoded()), value: $0.value) }
                .sorted { Self.canonicallyBefore($0.key, $1.key) }
            for entry in sorted {
                out.append(contentsOf: entry.key)
                entry.value.write(into: &out)
            }
        }
    }

    private static func canonicallyBefore(_ a: [UInt8], _ b: [UInt8]) -> Bool {
        if a.count != b.count { return a.count < b.count }
        for (x, y) in zip(a, b) where x != y { return x < y }
        return false
    }

    private static func head(_ out: inout [UInt8], _ major: UInt8, _ n: UInt64) {
        let m = major << 5
        switch n {
        case ..<24: out.append(m | UInt8(n))
        case ..<0x100: out.append(contentsOf: [m | 24, UInt8(n)])
        case ..<0x10000: out.append(m | 25); out.append(contentsOf: (0..<2).map { UInt8(truncatingIfNeeded: n >> (8 * (1 - $0))) })
        case ..<0x1_0000_0000: out.append(m | 26); out.append(contentsOf: (0..<4).map { UInt8(truncatingIfNeeded: n >> (8 * (3 - $0))) })
        default: out.append(m | 27); out.append(contentsOf: (0..<8).map { UInt8(truncatingIfNeeded: n >> (8 * (7 - $0))) })
        }
    }

    // MARK: Reading

    /// Decodes the first item at `offset` (anything after it, such as authenticator data
    /// extensions, is left), and says where it ended.
    static func decode(_ data: Data, at offset: Int = 0) throws -> (value: CBOR, end: Int) {
        var reader = Reader(bytes: Array(data), at: offset)
        let value = try reader.read()
        return (value, reader.at)
    }

    private struct Reader {
        let bytes: [UInt8]
        var at: Int

        mutating func byte() throws -> UInt8 {
            guard at < bytes.count else { throw Malformed(description: "CBOR cut short") }
            defer { at += 1 }
            return bytes[at]
        }

        mutating func length(_ info: UInt8) throws -> UInt64 {
            switch info {
            case ..<24: return UInt64(info)
            case 24: return UInt64(try byte())
            case 25, 26, 27:
                var n: UInt64 = 0
                for _ in 0..<(1 << (info - 24)) { n = n << 8 | UInt64(try byte()) }
                return n
            default: throw Malformed(description: "Unsupported CBOR length \(info)")
            }
        }

        mutating func take(_ n: UInt64) throws -> Data {
            guard n <= UInt64(bytes.count - at) else { throw Malformed(description: "CBOR cut short") }
            defer { at += Int(n) }
            return Data(bytes[at..<at + Int(n)])
        }

        mutating func count(_ info: UInt8) throws -> Int {
            let n = try length(info)
            // Every item takes at least a byte, so a count beyond what is left can't be right.
            guard n <= UInt64(bytes.count - at) else { throw Malformed(description: "CBOR cut short") }
            return Int(n)
        }

        mutating func read() throws -> CBOR {
            let first = try byte()
            let info = first & 0x1F
            switch first >> 5 {
            case 0:
                let n = try length(info)
                guard n <= UInt64(Int64.max) else { throw Malformed(description: "CBOR integer too large") }
                return .int(Int64(n))
            case 1:
                let n = try length(info)
                guard n <= UInt64(Int64.max) else { throw Malformed(description: "CBOR integer too large") }
                return .int(-1 - Int64(n))
            case 2: return .bytes(try take(try length(info)))
            case 3:
                guard let s = String(data: try take(try length(info)), encoding: .utf8) else { throw Malformed(description: "CBOR text isn't UTF-8") }
                return .text(s)
            case 4:
                let n = try count(info)
                var items = [CBOR]()
                for _ in 0..<n { items.append(try read()) }
                return .array(items)
            case 5:
                let n = try count(info)
                var entries = [Entry]()
                for _ in 0..<n {
                    let key = try read()
                    entries.append(Entry(key: key, value: try read()))
                }
                return .map(entries)
            case 6:
                // A tag: keep what it tags.
                _ = try length(info)
                return try read()
            default:
                switch first {
                case 0xF4: return .bool(false)
                case 0xF5: return .bool(true)
                case 0xF6, 0xF7: return .null
                default: throw Malformed(description: String(format: "Unsupported CBOR item 0x%02X", first))
                }
            }
        }
    }
}

extension CBOR: ExpressibleByIntegerLiteral, ExpressibleByStringLiteral, ExpressibleByBooleanLiteral,
    ExpressibleByArrayLiteral, ExpressibleByDictionaryLiteral {
    init(integerLiteral value: Int64) { self = .int(value) }
    init(stringLiteral value: String) { self = .text(value) }
    init(booleanLiteral value: Bool) { self = .bool(value) }
    init(arrayLiteral elements: CBOR...) { self = .array(elements) }
    init(dictionaryLiteral elements: (CBOR, CBOR)...) { self = .map(elements.map { Entry(key: $0.0, value: $0.1) }) }
}
