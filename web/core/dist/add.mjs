//region block: polyfills
if (typeof Math.imul === 'undefined') {
  Math.imul = function imul(a, b) {
    return (a & 4.29490176E9) * (b & 65535) + (a & 65535) * (b | 0) | 0;
  };
}
if (typeof ArrayBuffer.isView === 'undefined') {
  ArrayBuffer.isView = function (a) {
    return a != null && a.__proto__ != null && a.__proto__.__proto__ === Int8Array.prototype.__proto__;
  };
}
if (typeof Array.prototype.fill === 'undefined') {
  // Polyfill from https://developer.mozilla.org/en-US/docs/Web/JavaScript/Reference/Global_Objects/Array/fill#Polyfill
  Object.defineProperty(Array.prototype, 'fill', {value: function (value) {
    // Steps 1-2.
    if (this == null) {
      throw new TypeError('this is null or not defined');
    }
    var O = Object(this); // Steps 3-5.
    var len = O.length >>> 0; // Steps 6-7.
    var start = arguments[1];
    var relativeStart = start >> 0; // Step 8.
    var k = relativeStart < 0 ? Math.max(len + relativeStart, 0) : Math.min(relativeStart, len); // Steps 9-10.
    var end = arguments[2];
    var relativeEnd = end === undefined ? len : end >> 0; // Step 11.
    var finalValue = relativeEnd < 0 ? Math.max(len + relativeEnd, 0) : Math.min(relativeEnd, len); // Step 12.
    while (k < finalValue) {
      O[k] = value;
      k++;
    }
    ; // Step 13.
    return O;
  }});
}
[Int8Array, Int16Array, Uint16Array, Int32Array, Float32Array, Float64Array].forEach(function (TypedArray) {
  if (typeof TypedArray.prototype.fill === 'undefined') {
    Object.defineProperty(TypedArray.prototype, 'fill', {value: Array.prototype.fill});
  }
});
if (typeof Math.clz32 === 'undefined') {
  Math.clz32 = function (log, LN2) {
    return function (x) {
      var asUint = x >>> 0;
      if (asUint === 0) {
        return 32;
      }
      return 31 - (log(asUint) / LN2 | 0) | 0; // the "| 0" acts like math.floor
    };
  }(Math.log, Math.LN2);
}
if (typeof String.prototype.startsWith === 'undefined') {
  Object.defineProperty(String.prototype, 'startsWith', {value: function (searchString, position) {
    position = position || 0;
    return this.lastIndexOf(searchString, position) === position;
  }});
}
//endregion
//region block: imports
var imul_0 = Math.imul;
var isView = ArrayBuffer.isView;
var clz32 = Math.clz32;
//endregion
//region block: pre-declaration
class CharSequence {}
class Comparable {}
class Number_0 {}
class Sequence {}
class asSequence$$inlined$Sequence$1 {
  constructor($this_asSequence) {
    this.h1_1 = $this_asSequence;
  }
  w() {
    return this.h1_1.w();
  }
}
class Char {}
class Collection {}
class KtSet {}
class KtList {}
class Entry {}
class KtMap {}
class Companion {}
class Enum {
  constructor(name, ordinal) {
    this.r1_1 = name;
    this.s1_1 = ordinal;
  }
  t1(other) {
    return compareTo(this.s1_1, other.s1_1);
  }
  d(other) {
    return this.t1(other instanceof Enum ? other : THROW_CCE());
  }
  equals(other) {
    return this === other;
  }
  hashCode() {
    return identityHashCode(this);
  }
  toString() {
    return this.r1_1;
  }
}
class Companion_0 {
  constructor() {
    Companion_instance_0 = this;
    this.u1_1 = new Long(0, -2147483648);
    this.v1_1 = new Long(-1, 2147483647);
    this.w1_1 = 8;
    this.x1_1 = 64;
  }
}
class Long extends Number_0 {
  constructor(low, high) {
    Companion_getInstance_0();
    super();
    this.y1_1 = low;
    this.z1_1 = high;
  }
  a2(other) {
    return compare(this, other);
  }
  d(other) {
    return this.a2(other instanceof Long ? other : THROW_CCE());
  }
  toString() {
    return toStringImpl(this, 10);
  }
  equals(other) {
    var tmp;
    if (other instanceof Long) {
      tmp = equalsLong(this, other);
    } else {
      tmp = false;
    }
    return tmp;
  }
  hashCode() {
    return hashCode(this);
  }
  valueOf() {
    return toNumber(this);
  }
}
class FunctionAdapter {}
class Digit {
  constructor() {
    Digit_instance = this;
    var tmp = this;
    // Inline function 'kotlin.intArrayOf' call
    tmp.v2_1 = new Int32Array([48, 1632, 1776, 1984, 2406, 2534, 2662, 2790, 2918, 3046, 3174, 3302, 3430, 3558, 3664, 3792, 3872, 4160, 4240, 6112, 6160, 6470, 6608, 6784, 6800, 6992, 7088, 7232, 7248, 42528, 43216, 43264, 43472, 43504, 43600, 44016, 65296]);
  }
}
class Comparator {}
class Unit {
  toString() {
    return 'kotlin.Unit';
  }
}
class AbstractCollection {
  static y2($box) {
    return createThis(this, $box);
  }
  j1(element) {
    var tmp$ret$0;
    $l$block_0: {
      // Inline function 'kotlin.collections.any' call
      var tmp;
      if (isInterface(this, Collection)) {
        tmp = this.e1();
      } else {
        tmp = false;
      }
      if (tmp) {
        tmp$ret$0 = false;
        break $l$block_0;
      }
      var _iterator__ex2g4s = this.w();
      while (_iterator__ex2g4s.x()) {
        var element_0 = _iterator__ex2g4s.y();
        if (equals(element_0, element)) {
          tmp$ret$0 = true;
          break $l$block_0;
        }
      }
      tmp$ret$0 = false;
    }
    return tmp$ret$0;
  }
  k1(elements) {
    var tmp$ret$0;
    $l$block_0: {
      // Inline function 'kotlin.collections.all' call
      var tmp;
      if (isInterface(elements, Collection)) {
        tmp = elements.e1();
      } else {
        tmp = false;
      }
      if (tmp) {
        tmp$ret$0 = true;
        break $l$block_0;
      }
      var _iterator__ex2g4s = elements.w();
      while (_iterator__ex2g4s.x()) {
        var element = _iterator__ex2g4s.y();
        if (!this.j1(element)) {
          tmp$ret$0 = false;
          break $l$block_0;
        }
      }
      tmp$ret$0 = true;
    }
    return tmp$ret$0;
  }
  e1() {
    return this.z() === 0;
  }
  toString() {
    return joinToString_0(this, ', ', '[', ']', VOID, VOID, AbstractCollection$toString$lambda(this));
  }
  toArray() {
    return collectionToArray(this);
  }
}
class AbstractMutableCollection extends AbstractCollection {
  static x2() {
    return this.y2();
  }
  d1(elements) {
    this.z2();
    var modified = false;
    var _iterator__ex2g4s = elements.w();
    while (_iterator__ex2g4s.x()) {
      var element = _iterator__ex2g4s.y();
      if (this.v(element))
        modified = true;
    }
    return modified;
  }
  toJSON() {
    return this.toArray();
  }
  z2() {
  }
}
class IteratorImpl {
  constructor($outer) {
    this.c3_1 = $outer;
    this.a3_1 = 0;
    this.b3_1 = -1;
  }
  x() {
    return this.a3_1 < this.c3_1.z();
  }
  y() {
    if (!this.x())
      throw NoSuchElementException.d3();
    var tmp = this;
    var _unary__edvuaz = this.a3_1;
    this.a3_1 = _unary__edvuaz + 1 | 0;
    tmp.b3_1 = _unary__edvuaz;
    return this.c3_1.b1(this.b3_1);
  }
}
class AbstractMutableList extends AbstractMutableCollection {
  static k3() {
    var $this = this.x2();
    $this.j3_1 = 0;
    return $this;
  }
  v(element) {
    this.z2();
    this.n3(this.z(), element);
    return true;
  }
  w() {
    return new IteratorImpl(this);
  }
  j1(element) {
    return this.q3(element) >= 0;
  }
  q3(element) {
    var tmp$ret$0;
    $l$block: {
      // Inline function 'kotlin.collections.indexOfFirst' call
      var index = 0;
      var _iterator__ex2g4s = this.w();
      while (_iterator__ex2g4s.x()) {
        var item = _iterator__ex2g4s.y();
        if (equals(item, element)) {
          tmp$ret$0 = index;
          break $l$block;
        }
        index = index + 1 | 0;
      }
      tmp$ret$0 = -1;
    }
    return tmp$ret$0;
  }
  l1(fromIndex, toIndex) {
    return SubList.i3(this, fromIndex, toIndex);
  }
  equals(other) {
    if (other === this)
      return true;
    if (!(!(other == null) ? isInterface(other, KtList) : false))
      return false;
    return Companion_instance_4.r3(this, other);
  }
  hashCode() {
    return Companion_instance_4.s3(this);
  }
}
class SubList extends AbstractMutableList {
  constructor(list, fromIndex, toIndex) {
    return new.target.i3(list, fromIndex, toIndex);
  }
  static i3(list, fromIndex, toIndex) {
    var $this = this.k3();
    $this.f3_1 = list;
    $this.g3_1 = fromIndex;
    $this.h3_1 = 0;
    Companion_instance_4.m3($this.g3_1, toIndex, $this.f3_1.z());
    $this.h3_1 = toIndex - $this.g3_1 | 0;
    return $this;
  }
  n3(index, element) {
    Companion_instance_4.o3(index, this.h3_1);
    this.f3_1.n3(this.g3_1 + index | 0, element);
    this.h3_1 = this.h3_1 + 1 | 0;
  }
  b1(index) {
    Companion_instance_4.p3(index, this.h3_1);
    return this.f3_1.b1(this.g3_1 + index | 0);
  }
  w2(index, element) {
    Companion_instance_4.p3(index, this.h3_1);
    return this.f3_1.w2(this.g3_1 + index | 0, element);
  }
  z() {
    return this.h3_1;
  }
  z2() {
    return this.f3_1.z2();
  }
}
class AbstractMap {
  static a4() {
    var $this = createThis(this);
    $this.y3_1 = null;
    $this.z3_1 = null;
    return $this;
  }
  o1(key) {
    return !(implFindEntry(this, key) == null);
  }
  c4(entry) {
    if (!(!(entry == null) ? isInterface(entry, Entry) : false))
      return false;
    var key = entry.m1();
    var value = entry.n1();
    // Inline function 'kotlin.collections.get' call
    var ourValue = (isInterface(this, KtMap) ? this : THROW_CCE()).p1(key);
    if (!equals(value, ourValue)) {
      return false;
    }
    var tmp;
    if (ourValue == null) {
      // Inline function 'kotlin.collections.containsKey' call
      tmp = !(isInterface(this, KtMap) ? this : THROW_CCE()).o1(key);
    } else {
      tmp = false;
    }
    if (tmp) {
      return false;
    }
    return true;
  }
  equals(other) {
    if (other === this)
      return true;
    if (!(!(other == null) ? isInterface(other, KtMap) : false))
      return false;
    if (!(this.z() === other.z()))
      return false;
    var tmp0 = other.q1();
    var tmp$ret$0;
    $l$block_0: {
      // Inline function 'kotlin.collections.all' call
      var tmp;
      if (isInterface(tmp0, Collection)) {
        tmp = tmp0.e1();
      } else {
        tmp = false;
      }
      if (tmp) {
        tmp$ret$0 = true;
        break $l$block_0;
      }
      var _iterator__ex2g4s = tmp0.w();
      while (_iterator__ex2g4s.x()) {
        var element = _iterator__ex2g4s.y();
        if (!this.c4(element)) {
          tmp$ret$0 = false;
          break $l$block_0;
        }
      }
      tmp$ret$0 = true;
    }
    return tmp$ret$0;
  }
  p1(key) {
    var tmp0_safe_receiver = implFindEntry(this, key);
    return tmp0_safe_receiver == null ? null : tmp0_safe_receiver.n1();
  }
  hashCode() {
    return hashCode_0(this.q1());
  }
  e1() {
    return this.z() === 0;
  }
  z() {
    return this.q1().z();
  }
  toString() {
    var tmp = this.q1();
    return joinToString_0(tmp, ', ', '{', '}', VOID, VOID, AbstractMap$toString$lambda(this));
  }
}
class AbstractMutableMap extends AbstractMap {
  static x3() {
    var $this = this.a4();
    $this.v3_1 = null;
    $this.w3_1 = null;
    return $this;
  }
}
class AbstractMutableSet extends AbstractMutableCollection {
  static d4() {
    return this.x2();
  }
  equals(other) {
    if (other === this)
      return true;
    if (!(!(other == null) ? isInterface(other, KtSet) : false))
      return false;
    return Companion_instance_6.e4(this, other);
  }
  hashCode() {
    return Companion_instance_6.f4(this);
  }
}
class Companion_1 {
  constructor() {
    Companion_instance_1 = this;
    var tmp = this;
    // Inline function 'kotlin.also' call
    var this_0 = ArrayList.a1(0);
    this_0.t_1 = true;
    tmp.g4_1 = this_0;
  }
}
class ArrayList extends AbstractMutableList {
  constructor(array) {
    return new.target.u2(array);
  }
  static u2(array) {
    Companion_getInstance_1();
    var $this = this.k3();
    $this.s_1 = array;
    $this.t_1 = false;
    return $this;
  }
  static u() {
    Companion_getInstance_1();
    // Inline function 'kotlin.emptyArray' call
    var tmp$ret$0 = [];
    return this.u2(tmp$ret$0);
  }
  static a1(initialCapacity) {
    Companion_getInstance_1();
    // Inline function 'kotlin.emptyArray' call
    var tmp$ret$0 = [];
    var $this = this.u2(tmp$ret$0);
    // Inline function 'kotlin.require' call
    if (!(initialCapacity >= 0)) {
      var message = 'Negative initial capacity: ' + initialCapacity;
      throw IllegalArgumentException.o(toString_1(message));
    }
    return $this;
  }
  static c1(elements) {
    Companion_getInstance_1();
    // Inline function 'kotlin.collections.toTypedArray' call
    var tmp$ret$0 = copyToArray(elements);
    return this.u2(tmp$ret$0);
  }
  h4() {
    this.z2();
    this.t_1 = true;
    return this.z() > 0 ? this : Companion_getInstance_1().g4_1;
  }
  z() {
    return this.s_1.length;
  }
  b1(index) {
    return this.s_1[rangeCheck(this, index)];
  }
  w2(index, element) {
    this.z2();
    rangeCheck(this, index);
    // Inline function 'kotlin.apply' call
    var this_0 = this.s_1[index];
    this.s_1[index] = element;
    return this_0;
  }
  v(element) {
    this.z2();
    // Inline function 'kotlin.js.asDynamic' call
    this.s_1.push(element);
    this.j3_1 = this.j3_1 + 1 | 0;
    return true;
  }
  n3(index, element) {
    this.z2();
    // Inline function 'kotlin.js.asDynamic' call
    this.s_1.splice(insertionRangeCheck(this, index), 0, element);
    this.j3_1 = this.j3_1 + 1 | 0;
  }
  d1(elements) {
    this.z2();
    if (elements.e1())
      return false;
    var offset = increaseLength(this, elements.z());
    // Inline function 'kotlin.collections.forEachIndexed' call
    var index = 0;
    var _iterator__ex2g4s = elements.w();
    while (_iterator__ex2g4s.x()) {
      var item = _iterator__ex2g4s.y();
      var _unary__edvuaz = index;
      index = _unary__edvuaz + 1 | 0;
      var index_0 = checkIndexOverflow(_unary__edvuaz);
      this.s_1[offset + index_0 | 0] = item;
    }
    this.j3_1 = this.j3_1 + 1 | 0;
    return true;
  }
  q3(element) {
    return indexOf(this.s_1, element);
  }
  toString() {
    return arrayToString(this.s_1);
  }
  i4() {
    return [].slice.call(this.s_1);
  }
  toArray() {
    return this.i4();
  }
  z2() {
    if (this.t_1)
      throw UnsupportedOperationException.m4();
  }
}
class HashMap extends AbstractMutableMap {
  static t4(internalMap) {
    var $this = this.x3();
    init_kotlin_collections_HashMap($this);
    $this.r4_1 = internalMap;
    return $this;
  }
  static u4() {
    return this.t4(InternalHashMap.f5());
  }
  static g5(initialCapacity, loadFactor) {
    return this.t4(InternalHashMap.h5(initialCapacity, loadFactor));
  }
  static i5(initialCapacity) {
    return this.g5(initialCapacity, 1.0);
  }
  o1(key) {
    return this.r4_1.j5(key);
  }
  q1() {
    var tmp0_elvis_lhs = this.s4_1;
    var tmp;
    if (tmp0_elvis_lhs == null) {
      // Inline function 'kotlin.also' call
      var this_0 = HashMapEntrySet.l5(this.r4_1);
      this.s4_1 = this_0;
      tmp = this_0;
    } else {
      tmp = tmp0_elvis_lhs;
    }
    return tmp;
  }
  p1(key) {
    return this.r4_1.p1(key);
  }
  b4(key, value) {
    return this.r4_1.b4(key, value);
  }
  z() {
    return this.r4_1.z();
  }
}
class HashMapEntrySetBase extends AbstractMutableSet {
  static n5(backing) {
    var $this = this.d4();
    $this.m5_1 = backing;
    return $this;
  }
  z() {
    return this.m5_1.z();
  }
  e1() {
    return this.m5_1.z() === 0;
  }
  p5(element) {
    return this.m5_1.r5(element);
  }
  j1(element) {
    if (!(!(element == null) ? isInterface(element, Entry) : false))
      return false;
    return this.p5((!(element == null) ? isInterface(element, Entry) : false) ? element : THROW_CCE());
  }
  q5(element) {
    throw UnsupportedOperationException.m4();
  }
  v(element) {
    return this.q5((!(element == null) ? isInterface(element, Entry) : false) ? element : THROW_CCE());
  }
  d1(elements) {
    throw UnsupportedOperationException.m4();
  }
  k1(elements) {
    return this.m5_1.s5(elements);
  }
  z2() {
    return this.m5_1.t5();
  }
}
class HashMapEntrySet extends HashMapEntrySetBase {
  constructor(backing) {
    return new.target.l5(backing);
  }
  static l5(backing) {
    return this.n5(backing);
  }
  w() {
    return this.m5_1.o5();
  }
}
class HashSet extends AbstractMutableSet {
  static v5(map) {
    var $this = this.d4();
    init_kotlin_collections_HashSet($this);
    $this.u5_1 = map;
    return $this;
  }
  static w5() {
    return this.v5(InternalHashMap.f5());
  }
  static x5(elements) {
    var $this = this.v5(InternalHashMap.y5(elements.z()));
    var _iterator__ex2g4s = elements.w();
    while (_iterator__ex2g4s.x()) {
      var element = _iterator__ex2g4s.y();
      $this.u5_1.b4(element, true);
    }
    return $this;
  }
  static z5(initialCapacity, loadFactor) {
    return this.v5(InternalHashMap.h5(initialCapacity, loadFactor));
  }
  static a6(initialCapacity) {
    return this.z5(initialCapacity, 1.0);
  }
  v(element) {
    return this.u5_1.b4(element, true) == null;
  }
  j1(element) {
    return this.u5_1.j5(element);
  }
  e1() {
    return this.u5_1.z() === 0;
  }
  w() {
    return this.u5_1.b6();
  }
  z() {
    return this.u5_1.z();
  }
}
class Companion_2 {
  constructor() {
    this.n6_1 = -1640531527;
    this.o6_1 = 8;
    this.p6_1 = 2;
    this.q6_1 = -1;
  }
}
class Itr {
  constructor(map) {
    this.r6_1 = map;
    this.s6_1 = 0;
    this.t6_1 = -1;
    this.u6_1 = this.r6_1.c5_1;
    this.v6();
  }
  v6() {
    while (this.s6_1 < this.r6_1.a5_1 && this.r6_1.x4_1[this.s6_1] < 0) {
      this.s6_1 = this.s6_1 + 1 | 0;
    }
  }
  x() {
    return this.s6_1 < this.r6_1.a5_1;
  }
  w6() {
    if (!(this.r6_1.c5_1 === this.u6_1))
      throw ConcurrentModificationException.x6();
  }
}
class KeysItr extends Itr {
  y() {
    this.w6();
    if (this.s6_1 >= this.r6_1.a5_1)
      throw NoSuchElementException.d3();
    var tmp = this;
    var _unary__edvuaz = this.s6_1;
    this.s6_1 = _unary__edvuaz + 1 | 0;
    tmp.t6_1 = _unary__edvuaz;
    var result = this.r6_1.v4_1[this.t6_1];
    this.v6();
    return result;
  }
}
class EntriesItr extends Itr {
  y() {
    this.w6();
    if (this.s6_1 >= this.r6_1.a5_1)
      throw NoSuchElementException.d3();
    var tmp = this;
    var _unary__edvuaz = this.s6_1;
    this.s6_1 = _unary__edvuaz + 1 | 0;
    tmp.t6_1 = _unary__edvuaz;
    var result = new EntryRef(this.r6_1, this.t6_1);
    this.v6();
    return result;
  }
  g7() {
    if (this.s6_1 >= this.r6_1.a5_1)
      throw NoSuchElementException.d3();
    var tmp = this;
    var _unary__edvuaz = this.s6_1;
    this.s6_1 = _unary__edvuaz + 1 | 0;
    tmp.t6_1 = _unary__edvuaz;
    // Inline function 'kotlin.hashCode' call
    var tmp0_safe_receiver = this.r6_1.v4_1[this.t6_1];
    var tmp1_elvis_lhs = tmp0_safe_receiver == null ? null : hashCode_0(tmp0_safe_receiver);
    var tmp_0 = tmp1_elvis_lhs == null ? 0 : tmp1_elvis_lhs;
    // Inline function 'kotlin.hashCode' call
    var tmp0_safe_receiver_0 = ensureNotNull(this.r6_1.w4_1)[this.t6_1];
    var tmp1_elvis_lhs_0 = tmp0_safe_receiver_0 == null ? null : hashCode_0(tmp0_safe_receiver_0);
    var result = tmp_0 ^ (tmp1_elvis_lhs_0 == null ? 0 : tmp1_elvis_lhs_0);
    this.v6();
    return result;
  }
  h7(sb) {
    if (this.s6_1 >= this.r6_1.a5_1)
      throw NoSuchElementException.d3();
    var tmp = this;
    var _unary__edvuaz = this.s6_1;
    this.s6_1 = _unary__edvuaz + 1 | 0;
    tmp.t6_1 = _unary__edvuaz;
    var key = this.r6_1.v4_1[this.t6_1];
    if (equals(key, this.r6_1))
      sb.j7('(this Map)');
    else
      sb.i7(key);
    sb.k7(_Char___init__impl__6a9atx(61));
    var value = ensureNotNull(this.r6_1.w4_1)[this.t6_1];
    if (equals(value, this.r6_1))
      sb.j7('(this Map)');
    else
      sb.i7(value);
    this.v6();
  }
}
class EntryRef {
  constructor(map, index) {
    this.g6_1 = map;
    this.h6_1 = index;
    this.i6_1 = this.g6_1.c5_1;
  }
  m1() {
    checkForComodification(this);
    return this.g6_1.v4_1[this.h6_1];
  }
  n1() {
    checkForComodification(this);
    return ensureNotNull(this.g6_1.w4_1)[this.h6_1];
  }
  equals(other) {
    var tmp;
    var tmp_0;
    if (!(other == null) ? isInterface(other, Entry) : false) {
      tmp_0 = equals(other.m1(), this.m1());
    } else {
      tmp_0 = false;
    }
    if (tmp_0) {
      tmp = equals(other.n1(), this.n1());
    } else {
      tmp = false;
    }
    return tmp;
  }
  hashCode() {
    // Inline function 'kotlin.hashCode' call
    var tmp0_safe_receiver = this.m1();
    var tmp1_elvis_lhs = tmp0_safe_receiver == null ? null : hashCode_0(tmp0_safe_receiver);
    var tmp = tmp1_elvis_lhs == null ? 0 : tmp1_elvis_lhs;
    // Inline function 'kotlin.hashCode' call
    var tmp0_safe_receiver_0 = this.n1();
    var tmp1_elvis_lhs_0 = tmp0_safe_receiver_0 == null ? null : hashCode_0(tmp0_safe_receiver_0);
    return tmp ^ (tmp1_elvis_lhs_0 == null ? 0 : tmp1_elvis_lhs_0);
  }
  toString() {
    return toString_0(this.m1()) + '=' + toString_0(this.n1());
  }
}
class InternalMap {}
function containsAllEntries(m) {
  var tmp$ret$0;
  $l$block_0: {
    // Inline function 'kotlin.collections.all' call
    var tmp;
    if (isInterface(m, Collection)) {
      tmp = m.e1();
    } else {
      tmp = false;
    }
    if (tmp) {
      tmp$ret$0 = true;
      break $l$block_0;
    }
    var _iterator__ex2g4s = m.w();
    while (_iterator__ex2g4s.x()) {
      var element = _iterator__ex2g4s.y();
      // Inline function 'kotlin.js.unsafeCast' call
      // Inline function 'kotlin.js.asDynamic' call
      var entry = element;
      var tmp_0;
      if (!(entry == null) ? isInterface(entry, Entry) : false) {
        tmp_0 = this.o7(entry);
      } else {
        tmp_0 = false;
      }
      if (!tmp_0) {
        tmp$ret$0 = false;
        break $l$block_0;
      }
    }
    tmp$ret$0 = true;
  }
  return tmp$ret$0;
}
class InternalHashMap {
  constructor(keysArray, valuesArray, presenceArray, hashArray, maxProbeDistance, length) {
    return new.target.l7(keysArray, valuesArray, presenceArray, hashArray, maxProbeDistance, length);
  }
  static l7(keysArray, valuesArray, presenceArray, hashArray, maxProbeDistance, length) {
    var $this = createThis(this);
    $this.v4_1 = keysArray;
    $this.w4_1 = valuesArray;
    $this.x4_1 = presenceArray;
    $this.y4_1 = hashArray;
    $this.z4_1 = maxProbeDistance;
    $this.a5_1 = length;
    $this.b5_1 = computeShift(Companion_instance_2, _get_hashSize__tftcho($this));
    $this.c5_1 = 0;
    $this.d5_1 = 0;
    $this.e5_1 = false;
    return $this;
  }
  z() {
    return this.d5_1;
  }
  static f5() {
    return this.y5(8);
  }
  static y5(initialCapacity) {
    return this.l7(arrayOfUninitializedElements(initialCapacity), null, new Int32Array(initialCapacity), new Int32Array(computeHashSize(Companion_instance_2, initialCapacity)), 2, 0);
  }
  static h5(initialCapacity, loadFactor) {
    var $this = this.y5(initialCapacity);
    // Inline function 'kotlin.require' call
    if (!(loadFactor > 0)) {
      var message = 'Non-positive load factor: ' + loadFactor;
      throw IllegalArgumentException.o(toString_1(message));
    }
    return $this;
  }
  m7() {
    this.t5();
    this.e5_1 = true;
  }
  p1(key) {
    var index = findKey(this, key);
    if (index < 0)
      return null;
    return ensureNotNull(this.w4_1)[index];
  }
  j5(key) {
    return findKey(this, key) >= 0;
  }
  b4(key, value) {
    var index = addKey(this, key);
    var valuesArray = allocateValuesArray(this);
    if (index < 0) {
      var oldValue = valuesArray[(-index | 0) - 1 | 0];
      valuesArray[(-index | 0) - 1 | 0] = value;
      return oldValue;
    } else {
      valuesArray[index] = value;
      return null;
    }
  }
  equals(other) {
    var tmp;
    if (other === this) {
      tmp = true;
    } else {
      var tmp_0;
      if (!(other == null) ? isInterface(other, KtMap) : false) {
        tmp_0 = contentEquals(this, other);
      } else {
        tmp_0 = false;
      }
      tmp = tmp_0;
    }
    return tmp;
  }
  hashCode() {
    var result = 0;
    var it = this.o5();
    while (it.x()) {
      result = result + it.g7() | 0;
    }
    return result;
  }
  toString() {
    var sb = StringBuilder.n7(2 + imul_0(this.d5_1, 3) | 0);
    sb.j7('{');
    var i = 0;
    var it = this.o5();
    while (it.x()) {
      if (i > 0) {
        sb.j7(', ');
      }
      it.h7(sb);
      i = i + 1 | 0;
    }
    sb.j7('}');
    return sb.toString();
  }
  t5() {
    if (this.e5_1)
      throw UnsupportedOperationException.m4();
  }
  r5(entry) {
    var index = findKey(this, entry.m1());
    if (index < 0)
      return false;
    return equals(ensureNotNull(this.w4_1)[index], entry.n1());
  }
  o7(entry) {
    return this.r5(isInterface(entry, Entry) ? entry : THROW_CCE());
  }
  b6() {
    return new KeysItr(this);
  }
  o5() {
    return new EntriesItr(this);
  }
}
class EmptyHolder {
  constructor() {
    EmptyHolder_instance = this;
    var tmp = this;
    // Inline function 'kotlin.also' call
    var this_0 = InternalHashMap.y5(0);
    this_0.m7();
    tmp.p7_1 = LinkedHashMap.w7(this_0);
  }
}
class LinkedHashMap extends HashMap {
  static x7() {
    var $this = this.u4();
    init_kotlin_collections_LinkedHashMap($this);
    return $this;
  }
  static y7(initialCapacity) {
    var $this = this.i5(initialCapacity);
    init_kotlin_collections_LinkedHashMap($this);
    return $this;
  }
  static w7(internalMap) {
    var $this = this.t4(internalMap);
    init_kotlin_collections_LinkedHashMap($this);
    return $this;
  }
  h4() {
    this.r4_1.m7();
    var tmp;
    if (this.z() > 0) {
      tmp = this;
    } else {
      // Inline function 'kotlin.js.unsafeCast' call
      // Inline function 'kotlin.js.asDynamic' call
      tmp = EmptyHolder_getInstance().p7_1;
    }
    return tmp;
  }
}
class LinkedHashSet extends HashSet {
  static f1() {
    var $this = this.w5();
    init_kotlin_collections_LinkedHashSet($this);
    return $this;
  }
  static g1(elements) {
    var $this = this.x5(elements);
    init_kotlin_collections_LinkedHashSet($this);
    return $this;
  }
  static z7(initialCapacity, loadFactor) {
    var $this = this.z5(initialCapacity, loadFactor);
    init_kotlin_collections_LinkedHashSet($this);
    return $this;
  }
  static q(initialCapacity) {
    return this.z7(initialCapacity, 1.0);
  }
  z2() {
    return this.u5_1.t5();
  }
}
class Exception extends Error {
  static f8() {
    var $this = createExternalThis(this, Error, [null]);
    setPropertiesToThrowableInstance($this);
    init_kotlin_Exception($this);
    return $this;
  }
  static d2(message) {
    var $this = createExternalThis(this, Error, [message]);
    setPropertiesToThrowableInstance($this, message);
    init_kotlin_Exception($this);
    return $this;
  }
}
class RuntimeException extends Exception {
  static a8() {
    var $this = this.f8();
    init_kotlin_RuntimeException($this);
    return $this;
  }
  static l6(message) {
    var $this = this.d2(message);
    init_kotlin_RuntimeException($this);
    return $this;
  }
}
class UnsupportedOperationException extends RuntimeException {
  static m4() {
    var $this = this.a8();
    init_kotlin_UnsupportedOperationException($this);
    return $this;
  }
  static b8(message) {
    var $this = this.l6(message);
    init_kotlin_UnsupportedOperationException($this);
    return $this;
  }
}
class IllegalArgumentException extends RuntimeException {
  static e8() {
    var $this = this.a8();
    init_kotlin_IllegalArgumentException($this);
    return $this;
  }
  static o(message) {
    var $this = this.l6(message);
    init_kotlin_IllegalArgumentException($this);
    return $this;
  }
}
class NoSuchElementException extends RuntimeException {
  static d3() {
    var $this = this.a8();
    init_kotlin_NoSuchElementException($this);
    return $this;
  }
  static k(message) {
    var $this = this.l6(message);
    init_kotlin_NoSuchElementException($this);
    return $this;
  }
}
class IndexOutOfBoundsException extends RuntimeException {
  static j8() {
    var $this = this.a8();
    init_kotlin_IndexOutOfBoundsException($this);
    return $this;
  }
  static k8(message) {
    var $this = this.l6(message);
    init_kotlin_IndexOutOfBoundsException($this);
    return $this;
  }
}
class IllegalStateException extends RuntimeException {
  static l8() {
    var $this = this.a8();
    init_kotlin_IllegalStateException($this);
    return $this;
  }
  static h2(message) {
    var $this = this.l6(message);
    init_kotlin_IllegalStateException($this);
    return $this;
  }
}
class ConcurrentModificationException extends RuntimeException {
  static x6() {
    var $this = this.a8();
    init_kotlin_ConcurrentModificationException($this);
    return $this;
  }
  static f6(message) {
    var $this = this.l6(message);
    init_kotlin_ConcurrentModificationException($this);
    return $this;
  }
}
class ArithmeticException extends RuntimeException {
  static p8() {
    var $this = this.a8();
    init_kotlin_ArithmeticException($this);
    return $this;
  }
  static q8(message) {
    var $this = this.l6(message);
    init_kotlin_ArithmeticException($this);
    return $this;
  }
}
class NumberFormatException extends IllegalArgumentException {
  static v8() {
    var $this = this.e8();
    init_kotlin_NumberFormatException($this);
    return $this;
  }
  static w8(message) {
    var $this = this.o(message);
    init_kotlin_NumberFormatException($this);
    return $this;
  }
}
class NoWhenBranchMatchedException extends RuntimeException {
  static l2() {
    var $this = this.a8();
    init_kotlin_NoWhenBranchMatchedException($this);
    return $this;
  }
}
class NullPointerException extends RuntimeException {
  static p2() {
    var $this = this.a8();
    init_kotlin_NullPointerException($this);
    return $this;
  }
}
class ClassCastException extends RuntimeException {
  static t2() {
    var $this = this.a8();
    init_kotlin_ClassCastException($this);
    return $this;
  }
}
class KClassImpl {
  equals(other) {
    var tmp;
    if (other instanceof NothingKClassImpl) {
      tmp = false;
    } else {
      if (other instanceof KClassImpl) {
        tmp = (equals(this.a9(), other.a9()) && this.b9() == other.b9());
      } else {
        tmp = false;
      }
    }
    return tmp;
  }
  hashCode() {
    var tmp0_safe_receiver = this.b9();
    var tmp1_elvis_lhs = tmp0_safe_receiver == null ? null : getStringHashCode(tmp0_safe_receiver);
    return tmp1_elvis_lhs == null ? 0 : tmp1_elvis_lhs;
  }
  toString() {
    return 'class ' + this.b9();
  }
}
class PrimitiveKClassImpl extends KClassImpl {
  constructor(jClass, simpleName, isInstanceFunction) {
    super();
    this.x8_1 = jClass;
    this.y8_1 = simpleName;
    this.z8_1 = isInstanceFunction;
  }
  a9() {
    return this.x8_1;
  }
  b9() {
    return this.y8_1;
  }
}
class NothingKClassImpl extends KClassImpl {}
class KProperty1 {}
class StringBuilder {
  constructor(content) {
    return new.target.c9(content);
  }
  static c9(content) {
    var $this = createThis(this);
    $this.e_1 = content;
    return $this;
  }
  static n7(capacity) {
    return this.f();
  }
  static f() {
    return this.c9('');
  }
  a() {
    // Inline function 'kotlin.js.asDynamic' call
    return this.e_1.length;
  }
  b(index) {
    // Inline function 'kotlin.text.getOrElse' call
    var this_0 = this.e_1;
    var tmp;
    if (0 <= index ? index <= (charSequenceLength(this_0) - 1 | 0) : false) {
      tmp = charSequenceGet(this_0, index);
    } else {
      throw IndexOutOfBoundsException.k8('index: ' + index + ', length: ' + this.a() + '}');
    }
    return tmp;
  }
  c(startIndex, endIndex) {
    return substring(this.e_1, startIndex, endIndex);
  }
  k7(value) {
    this.e_1 = this.e_1 + toString(value);
    return this;
  }
  g(value) {
    this.e_1 = this.e_1 + toString_0(value);
    return this;
  }
  d9(value, startIndex, endIndex) {
    return this.e9(value == null ? 'null' : value, startIndex, endIndex);
  }
  i7(value) {
    this.e_1 = this.e_1 + toString_0(value);
    return this;
  }
  j7(value) {
    var tmp = this;
    var tmp_0 = this.e_1;
    tmp.e_1 = tmp_0 + (value == null ? 'null' : value);
    return this;
  }
  toString() {
    return this.e_1;
  }
  e9(value, startIndex, endIndex) {
    var stringCsq = toString_1(value);
    Companion_instance_4.f9(startIndex, endIndex, stringCsq.length);
    this.e_1 = this.e_1 + substring(stringCsq, startIndex, endIndex);
    return this;
  }
}
class Companion_3 {
  constructor() {
    Companion_instance_3 = this;
    this.l9_1 = new RegExp('[\\\\^$*+?.()|[\\]{}]', 'g');
    this.m9_1 = new RegExp('[\\\\$]', 'g');
    this.n9_1 = new RegExp('\\$', 'g');
  }
  o9(literal) {
    // Inline function 'kotlin.text.nativeReplace' call
    var pattern = this.l9_1;
    // Inline function 'kotlin.js.asDynamic' call
    return literal.replace(pattern, '\\$&');
  }
}
class Regex {
  constructor(pattern, options) {
    return new.target.q9(pattern, options);
  }
  static q9(pattern, options) {
    Companion_getInstance_3();
    var $this = createThis(this);
    $this.g9_1 = pattern;
    $this.h9_1 = toSet_0(options);
    $this.i9_1 = new RegExp(pattern, toFlags(options, 'gu'));
    $this.j9_1 = null;
    $this.k9_1 = null;
    return $this;
  }
  static r9(pattern, option) {
    Companion_getInstance_3();
    return this.q9(pattern, setOf(option));
  }
  static s9(pattern) {
    Companion_getInstance_3();
    return this.q9(pattern, emptySet());
  }
  t9(input) {
    reset(this.i9_1);
    var match = this.i9_1.exec(toString_1(input));
    return !(match == null) && match.index === 0 && this.i9_1.lastIndex === charSequenceLength(input);
  }
  u9(input) {
    reset(this.i9_1);
    return this.i9_1.test(toString_1(input));
  }
  p9(input, startIndex) {
    if (startIndex < 0 || startIndex > charSequenceLength(input)) {
      throw IndexOutOfBoundsException.k8('Start index out of bounds: ' + startIndex + ', input length: ' + charSequenceLength(input));
    }
    return findNext(this.i9_1, toString_1(input), startIndex, this.i9_1);
  }
  v9(input, startIndex, $super) {
    startIndex = startIndex === VOID ? 0 : startIndex;
    return $super === VOID ? this.p9(input, startIndex) : $super.p9.call(this, input, startIndex);
  }
  w9(input, startIndex) {
    if (startIndex < 0 || startIndex > charSequenceLength(input)) {
      throw IndexOutOfBoundsException.k8('Start index out of bounds: ' + startIndex + ', input length: ' + charSequenceLength(input));
    }
    var tmp = Regex$findAll$lambda(this, input, startIndex);
    return generateSequence(tmp, Regex$findAll$lambda_0);
  }
  x9(input, startIndex, $super) {
    startIndex = startIndex === VOID ? 0 : startIndex;
    return $super === VOID ? this.w9(input, startIndex) : $super.w9.call(this, input, startIndex);
  }
  y9(input) {
    return findNext(initMatchesEntirePattern(this), toString_1(input), 0, this.i9_1);
  }
  z9(input, index) {
    if (index < 0 || index > charSequenceLength(input)) {
      throw IndexOutOfBoundsException.k8('index out of bounds: ' + index + ', input length: ' + charSequenceLength(input));
    }
    return findNext(initStickyPattern(this), toString_1(input), index, this.i9_1);
  }
  aa(input, replacement) {
    if (!contains_1(replacement, _Char___init__impl__6a9atx(92)) && !contains_1(replacement, _Char___init__impl__6a9atx(36))) {
      var tmp0 = toString_1(input);
      // Inline function 'kotlin.text.nativeReplace' call
      var pattern = this.i9_1;
      // Inline function 'kotlin.js.asDynamic' call
      return tmp0.replace(pattern, replacement);
    }
    return this.ba(input, Regex$replace$lambda(replacement));
  }
  ba(input, transform) {
    var match = this.v9(input);
    if (match == null)
      return toString_1(input);
    var lastStart = 0;
    var length = charSequenceLength(input);
    var sb = StringBuilder.n7(length);
    do {
      var foundMatch = ensureNotNull(match);
      sb.d9(input, lastStart, foundMatch.ca().ga());
      sb.g(transform(foundMatch));
      lastStart = foundMatch.ca().ha() + 1 | 0;
      match = foundMatch.y();
    }
     while (lastStart < length && !(match == null));
    if (lastStart < length) {
      sb.d9(input, lastStart, length);
    }
    return sb.toString();
  }
  toString() {
    return this.i9_1.toString();
  }
}
class RegexOption extends Enum {
  constructor(name, ordinal, value) {
    super(name, ordinal);
    this.ka_1 = value;
  }
}
class MatchGroup {
  constructor(value) {
    this.ma_1 = value;
  }
  toString() {
    return 'MatchGroup(value=' + this.ma_1 + ')';
  }
  hashCode() {
    return getStringHashCode(this.ma_1);
  }
  equals(other) {
    if (this === other)
      return true;
    if (!(other instanceof MatchGroup))
      return false;
    if (!(this.ma_1 === other.ma_1))
      return false;
    return true;
  }
}
class MatchNamedGroupCollection {}
class findNext$1$groups$1 extends AbstractCollection {
  constructor($match, this$0) {
    return new.target.xa($match, this$0);
  }
  static xa($match, this$0, $box) {
    if ($box === VOID)
      $box = {};
    $box.oa_1 = $match;
    $box.pa_1 = this$0;
    return this.y2($box);
  }
  z() {
    return this.oa_1.length;
  }
  w() {
    var tmp = asSequence(get_indices(this));
    return map(tmp, findNext$o$groups$o$iterator$lambda(this)).w();
  }
  b1(index) {
    // Inline function 'kotlin.js.get' call
    // Inline function 'kotlin.js.asDynamic' call
    var tmp0_safe_receiver = this.oa_1[index];
    var tmp;
    if (tmp0_safe_receiver == null) {
      tmp = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp = new MatchGroup(tmp0_safe_receiver);
    }
    return tmp;
  }
  na(name) {
    // Inline function 'kotlin.js.asDynamic' call
    var tmp0_elvis_lhs = this.oa_1.groups;
    var tmp;
    if (tmp0_elvis_lhs == null) {
      throw IllegalArgumentException.o('Capturing group with name {' + name + '} does not exist. No named capturing group was defined in Regex');
    } else {
      tmp = tmp0_elvis_lhs;
    }
    var groups = tmp;
    if (!hasOwnPrototypeProperty(this.pa_1, groups, name))
      throw IllegalArgumentException.o('Capturing group with name {' + name + '} does not exist');
    var value = groups[name];
    var tmp_0;
    if (value == undefined) {
      tmp_0 = null;
    } else {
      tmp_0 = new MatchGroup((!(value == null) ? typeof value === 'string' : false) ? value : THROW_CCE());
    }
    return tmp_0;
  }
}
class AbstractList extends AbstractCollection {
  static ab($box) {
    return this.y2($box);
  }
  w() {
    return new IteratorImpl_0(this);
  }
  l1(fromIndex, toIndex) {
    return SubList_0.ib(this, fromIndex, toIndex);
  }
  equals(other) {
    if (other === this)
      return true;
    if (!(!(other == null) ? isInterface(other, KtList) : false))
      return false;
    return Companion_instance_4.r3(this, other);
  }
  hashCode() {
    return Companion_instance_4.s3(this);
  }
}
class findNext$1$groupValues$1 extends AbstractList {
  constructor($match) {
    return new.target.za($match);
  }
  static za($match, $box) {
    if ($box === VOID)
      $box = {};
    $box.ya_1 = $match;
    return this.ab($box);
  }
  z() {
    return this.ya_1.length;
  }
  b1(index) {
    // Inline function 'kotlin.js.get' call
    // Inline function 'kotlin.js.asDynamic' call
    var tmp0_elvis_lhs = this.ya_1[index];
    return tmp0_elvis_lhs == null ? '' : tmp0_elvis_lhs;
  }
}
class MatchResult {}
function get_destructured() {
  return new Destructured(this);
}
class findNext$1 {
  constructor($range, $match, $nextPattern, $input) {
    this.ta_1 = $range;
    this.ua_1 = $match;
    this.va_1 = $nextPattern;
    this.wa_1 = $input;
    this.qa_1 = $range;
    var tmp = this;
    tmp.ra_1 = findNext$1$groups$1.xa($match, this);
    this.sa_1 = null;
  }
  ca() {
    return this.qa_1;
  }
  n1() {
    // Inline function 'kotlin.js.get' call
    // Inline function 'kotlin.js.asDynamic' call
    var tmp$ret$0 = this.ua_1[0];
    return ensureNotNull(tmp$ret$0);
  }
  la() {
    return this.ra_1;
  }
  bb() {
    if (this.sa_1 == null) {
      var tmp = this;
      tmp.sa_1 = findNext$1$groupValues$1.za(this.ua_1);
    }
    return ensureNotNull(this.sa_1);
  }
  y() {
    return findNext(this.va_1, this.wa_1, this.ta_1.e1() ? advanceToNextCharacter(this, this.ta_1.ga()) : this.ta_1.ha() + 1 | 0, this.va_1);
  }
}
class sam$kotlin_Comparator$0 {
  constructor(function_0) {
    this.db_1 = function_0;
  }
  eb(a, b) {
    return this.db_1(a, b);
  }
  compare(a, b) {
    return this.eb(a, b);
  }
  b2() {
    return this.db_1;
  }
  equals(other) {
    var tmp;
    if (!(other == null) ? isInterface(other, Comparator) : false) {
      var tmp_0;
      if (!(other == null) ? isInterface(other, FunctionAdapter) : false) {
        tmp_0 = equals(this.b2(), other.b2());
      } else {
        tmp_0 = false;
      }
      tmp = tmp_0;
    } else {
      tmp = false;
    }
    return tmp;
  }
  hashCode() {
    return hashCode_0(this.b2());
  }
}
class SubList_0 extends AbstractList {
  constructor(list, fromIndex, toIndex) {
    return new.target.ib(list, fromIndex, toIndex);
  }
  static ib(list, fromIndex, toIndex) {
    var $this = this.ab();
    $this.fb_1 = list;
    $this.gb_1 = fromIndex;
    $this.hb_1 = 0;
    Companion_instance_4.m3($this.gb_1, toIndex, $this.fb_1.z());
    $this.hb_1 = toIndex - $this.gb_1 | 0;
    return $this;
  }
  b1(index) {
    Companion_instance_4.p3(index, this.hb_1);
    return this.fb_1.b1(this.gb_1 + index | 0);
  }
  z() {
    return this.hb_1;
  }
  l1(fromIndex, toIndex) {
    Companion_instance_4.m3(fromIndex, toIndex, this.hb_1);
    return SubList_0.ib(this.fb_1, this.gb_1 + fromIndex | 0, this.gb_1 + toIndex | 0);
  }
}
class IteratorImpl_0 {
  constructor($outer) {
    this.kb_1 = $outer;
    this.jb_1 = 0;
  }
  x() {
    return this.jb_1 < this.kb_1.z();
  }
  y() {
    if (!this.x())
      throw NoSuchElementException.d3();
    var _unary__edvuaz = this.jb_1;
    this.jb_1 = _unary__edvuaz + 1 | 0;
    return this.kb_1.b1(_unary__edvuaz);
  }
}
class Companion_4 {
  constructor() {
    this.l3_1 = 2147483639;
  }
  p3(index, size) {
    if (index < 0 || index >= size) {
      throw IndexOutOfBoundsException.k8('index: ' + index + ', size: ' + size);
    }
  }
  o3(index, size) {
    if (index < 0 || index > size) {
      throw IndexOutOfBoundsException.k8('index: ' + index + ', size: ' + size);
    }
  }
  m3(fromIndex, toIndex, size) {
    if (fromIndex < 0 || toIndex > size) {
      throw IndexOutOfBoundsException.k8('fromIndex: ' + fromIndex + ', toIndex: ' + toIndex + ', size: ' + size);
    }
    if (fromIndex > toIndex) {
      throw IllegalArgumentException.o('fromIndex: ' + fromIndex + ' > toIndex: ' + toIndex);
    }
  }
  f9(startIndex, endIndex, size) {
    if (startIndex < 0 || endIndex > size) {
      throw IndexOutOfBoundsException.k8('startIndex: ' + startIndex + ', endIndex: ' + endIndex + ', size: ' + size);
    }
    if (startIndex > endIndex) {
      throw IllegalArgumentException.o('startIndex: ' + startIndex + ' > endIndex: ' + endIndex);
    }
  }
  m6(oldCapacity, minCapacity) {
    var newCapacity = oldCapacity + (oldCapacity >> 1) | 0;
    if ((newCapacity - minCapacity | 0) < 0)
      newCapacity = minCapacity;
    if ((newCapacity - 2147483639 | 0) > 0)
      newCapacity = minCapacity > 2147483639 ? 2147483647 : 2147483639;
    return newCapacity;
  }
  s3(c) {
    var hashCode = 1;
    var _iterator__ex2g4s = c.w();
    while (_iterator__ex2g4s.x()) {
      var e = _iterator__ex2g4s.y();
      var tmp = imul_0(31, hashCode);
      var tmp1_elvis_lhs = e == null ? null : hashCode_0(e);
      hashCode = tmp + (tmp1_elvis_lhs == null ? 0 : tmp1_elvis_lhs) | 0;
    }
    return hashCode;
  }
  r3(c, other) {
    if (!(c.z() === other.z()))
      return false;
    var otherIterator = other.w();
    var _iterator__ex2g4s = c.w();
    while (_iterator__ex2g4s.x()) {
      var elem = _iterator__ex2g4s.y();
      var elemOther = otherIterator.y();
      if (!equals(elem, elemOther)) {
        return false;
      }
    }
    return true;
  }
}
class Companion_5 {}
class Companion_6 {
  f4(c) {
    var hashCode = 0;
    var _iterator__ex2g4s = c.w();
    while (_iterator__ex2g4s.x()) {
      var element = _iterator__ex2g4s.y();
      var tmp = hashCode;
      var tmp1_elvis_lhs = element == null ? null : hashCode_0(element);
      hashCode = tmp + (tmp1_elvis_lhs == null ? 0 : tmp1_elvis_lhs) | 0;
    }
    return hashCode;
  }
  e4(c, other) {
    if (!(c.z() === other.z()))
      return false;
    return c.k1(other);
  }
}
class EmptyIterator {
  x() {
    return false;
  }
  y() {
    throw NoSuchElementException.d3();
  }
}
class EmptyList {
  constructor() {
    EmptyList_instance = this;
    this.lb_1 = new Long(-1478467534, -1720727600);
  }
  equals(other) {
    var tmp;
    if (!(other == null) ? isInterface(other, KtList) : false) {
      tmp = other.e1();
    } else {
      tmp = false;
    }
    return tmp;
  }
  hashCode() {
    return 1;
  }
  toString() {
    return '[]';
  }
  z() {
    return 0;
  }
  e1() {
    return true;
  }
  mb(element) {
    return false;
  }
  j1(element) {
    if (!false)
      return false;
    var tmp;
    if (false) {
      tmp = element;
    } else {
      tmp = THROW_CCE();
    }
    return this.mb(tmp);
  }
  b1(index) {
    throw IndexOutOfBoundsException.k8("Empty list doesn't contain element at index " + index + '.');
  }
  w() {
    return EmptyIterator_instance;
  }
  l1(fromIndex, toIndex) {
    if (fromIndex === 0 && toIndex === 0)
      return this;
    throw IndexOutOfBoundsException.k8('fromIndex: ' + fromIndex + ', toIndex: ' + toIndex);
  }
}
class MapWithDefault {}
class EmptyMap {
  constructor() {
    EmptyMap_instance = this;
    this.sb_1 = new Long(-888910638, 1920087921);
  }
  equals(other) {
    var tmp;
    if (!(other == null) ? isInterface(other, KtMap) : false) {
      tmp = other.e1();
    } else {
      tmp = false;
    }
    return tmp;
  }
  hashCode() {
    return 0;
  }
  toString() {
    return '{}';
  }
  z() {
    return 0;
  }
  e1() {
    return true;
  }
  tb(key) {
    return false;
  }
  o1(key) {
    if (!true)
      return false;
    return this.tb(key);
  }
  ub(key) {
    return null;
  }
  p1(key) {
    if (!true)
      return null;
    return this.ub(key);
  }
  q1() {
    return EmptySet_getInstance();
  }
}
class IntIterator {
  y() {
    return this.vb();
  }
}
class TransformingSequence$iterator$1 {
  constructor(this$0) {
    this.xb_1 = this$0;
    this.wb_1 = this$0.yb_1.w();
  }
  y() {
    return this.xb_1.zb_1(this.wb_1.y());
  }
  x() {
    return this.wb_1.x();
  }
}
class TransformingSequence {
  constructor(sequence, transformer) {
    this.yb_1 = sequence;
    this.zb_1 = transformer;
  }
  w() {
    return new TransformingSequence$iterator$1(this);
  }
}
class FilteringSequence$iterator$1 {
  constructor(this$0) {
    this.dc_1 = this$0;
    this.ac_1 = this$0.ec_1.w();
    this.bc_1 = -1;
    this.cc_1 = null;
  }
  y() {
    if (this.bc_1 === -1) {
      calcNext(this);
    }
    if (this.bc_1 === 0)
      throw NoSuchElementException.d3();
    var result = this.cc_1;
    this.cc_1 = null;
    this.bc_1 = -1;
    return result;
  }
  x() {
    if (this.bc_1 === -1) {
      calcNext(this);
    }
    return this.bc_1 === 1;
  }
}
class FilteringSequence {
  constructor(sequence, sendWhen, predicate) {
    sendWhen = sendWhen === VOID ? true : sendWhen;
    this.ec_1 = sequence;
    this.fc_1 = sendWhen;
    this.gc_1 = predicate;
  }
  w() {
    return new FilteringSequence$iterator$1(this);
  }
}
class GeneratorSequence$iterator$1 {
  constructor(this$0) {
    this.jc_1 = this$0;
    this.hc_1 = null;
    this.ic_1 = -2;
  }
  y() {
    if (this.ic_1 < 0) {
      calcNext_0(this);
    }
    if (this.ic_1 === 0)
      throw NoSuchElementException.d3();
    var tmp = this.hc_1;
    var result = !(tmp == null) ? tmp : THROW_CCE();
    this.ic_1 = -1;
    return result;
  }
  x() {
    if (this.ic_1 < 0) {
      calcNext_0(this);
    }
    return this.ic_1 === 1;
  }
}
class GeneratorSequence {
  constructor(getInitialValue, getNextValue) {
    this.kc_1 = getInitialValue;
    this.lc_1 = getNextValue;
  }
  w() {
    return new GeneratorSequence$iterator$1(this);
  }
}
class EmptySet {
  constructor() {
    EmptySet_instance = this;
    this.mc_1 = new Long(1993859828, 793161749);
  }
  equals(other) {
    var tmp;
    if (!(other == null) ? isInterface(other, KtSet) : false) {
      tmp = other.e1();
    } else {
      tmp = false;
    }
    return tmp;
  }
  hashCode() {
    return 0;
  }
  toString() {
    return '[]';
  }
  z() {
    return 0;
  }
  e1() {
    return true;
  }
  mb(element) {
    return false;
  }
  j1(element) {
    if (!false)
      return false;
    var tmp;
    if (false) {
      tmp = element;
    } else {
      tmp = THROW_CCE();
    }
    return this.mb(tmp);
  }
  nc(elements) {
    return elements.e1();
  }
  k1(elements) {
    return this.nc(elements);
  }
  w() {
    return EmptyIterator_instance;
  }
}
class NaturalOrderComparator {
  oc(a, b) {
    return compareTo(a, b);
  }
  compare(a, b) {
    var tmp = (!(a == null) ? isComparable(a) : false) ? a : THROW_CCE();
    return this.oc(tmp, (!(b == null) ? isComparable(b) : false) ? b : THROW_CCE());
  }
}
class Companion_7 {
  constructor() {
    Companion_instance_7 = this;
    this.pc_1 = new IntRange(1, 0);
  }
}
class IntProgression {
  constructor(start, endInclusive, step) {
    if (step === 0)
      throw IllegalArgumentException.o('Step must be non-zero.');
    if (step === -2147483648)
      throw IllegalArgumentException.o('Step must be greater than Int.MIN_VALUE to avoid overflow on negation.');
    this.qc_1 = start;
    this.rc_1 = getProgressionLastElement(start, endInclusive, step);
    this.sc_1 = step;
  }
  w() {
    return new IntProgressionIterator(this.qc_1, this.rc_1, this.sc_1);
  }
  e1() {
    return this.sc_1 > 0 ? this.qc_1 > this.rc_1 : this.qc_1 < this.rc_1;
  }
  equals(other) {
    var tmp;
    if (other instanceof IntProgression) {
      tmp = this.e1() && other.e1() || (this.qc_1 === other.qc_1 && this.rc_1 === other.rc_1 && this.sc_1 === other.sc_1);
    } else {
      tmp = false;
    }
    return tmp;
  }
  hashCode() {
    return this.e1() ? -1 : imul_0(31, imul_0(31, this.qc_1) + this.rc_1 | 0) + this.sc_1 | 0;
  }
  toString() {
    return this.sc_1 > 0 ? '' + this.qc_1 + '..' + this.rc_1 + ' step ' + this.sc_1 : '' + this.qc_1 + ' downTo ' + this.rc_1 + ' step ' + (-this.sc_1 | 0);
  }
}
class IntRange extends IntProgression {
  constructor(start, endInclusive) {
    Companion_getInstance_7();
    super(start, endInclusive, 1);
  }
  ga() {
    return this.qc_1;
  }
  ha() {
    return this.rc_1;
  }
  e1() {
    return this.qc_1 > this.rc_1;
  }
  equals(other) {
    var tmp;
    if (other instanceof IntRange) {
      tmp = this.e1() && other.e1() || (this.qc_1 === other.qc_1 && this.rc_1 === other.rc_1);
    } else {
      tmp = false;
    }
    return tmp;
  }
  hashCode() {
    return this.e1() ? -1 : imul_0(31, this.qc_1) + this.rc_1 | 0;
  }
  toString() {
    return '' + this.qc_1 + '..' + this.rc_1;
  }
}
class IntProgressionIterator extends IntIterator {
  constructor(first, last, step) {
    super();
    this.tc_1 = step;
    this.uc_1 = last;
    this.vc_1 = this.tc_1 > 0 ? first <= last : first >= last;
    this.wc_1 = this.vc_1 ? first : this.uc_1;
  }
  x() {
    return this.vc_1;
  }
  vb() {
    var value = this.wc_1;
    if (value === this.uc_1) {
      if (!this.vc_1)
        throw NoSuchElementException.d3();
      this.vc_1 = false;
    } else {
      this.wc_1 = this.wc_1 + this.tc_1 | 0;
    }
    return value;
  }
}
class Companion_8 {
  i1(rangeStart, rangeEnd, step) {
    return new IntProgression(rangeStart, rangeEnd, step);
  }
}
class Destructured {
  constructor(match) {
    this.yc_1 = match;
  }
}
class UnsafeLazyImpl {
  constructor(initializer) {
    this.zc_1 = initializer;
    this.ad_1 = UNINITIALIZED_VALUE_instance;
  }
  n1() {
    if (this.ad_1 === UNINITIALIZED_VALUE_instance) {
      this.ad_1 = ensureNotNull(this.zc_1)();
      this.zc_1 = null;
    }
    return this.ad_1;
  }
  bd() {
    return !(this.ad_1 === UNINITIALIZED_VALUE_instance);
  }
  toString() {
    return this.bd() ? toString_0(this.n1()) : 'Lazy value not initialized yet.';
  }
}
class UNINITIALIZED_VALUE {}
class Pair {
  constructor(first, second) {
    this.ob_1 = first;
    this.pb_1 = second;
  }
  toString() {
    return '(' + toString_0(this.ob_1) + ', ' + toString_0(this.pb_1) + ')';
  }
  qb() {
    return this.ob_1;
  }
  rb() {
    return this.pb_1;
  }
  hashCode() {
    var result = this.ob_1 == null ? 0 : hashCode_0(this.ob_1);
    result = imul_0(result, 31) + (this.pb_1 == null ? 0 : hashCode_0(this.pb_1)) | 0;
    return result;
  }
  equals(other) {
    if (this === other)
      return true;
    if (!(other instanceof Pair))
      return false;
    if (!equals(this.ob_1, other.ob_1))
      return false;
    if (!equals(this.pb_1, other.pb_1))
      return false;
    return true;
  }
}
class AddCalendar {
  constructor(yearOf, dateOf, dateLabel, weekdayName) {
    this.cd_1 = yearOf;
    this.dd_1 = dateOf;
    this.ed_1 = dateLabel;
    this.fd_1 = weekdayName;
  }
  gd(word) {
    var tmp0_elvis_lhs = get_dayMonth().y9(word);
    var tmp;
    if (tmp0_elvis_lhs == null) {
      return true;
    } else {
      tmp = tmp0_elvis_lhs;
    }
    var m = tmp;
    var tmp1_elvis_lhs = toIntOrNull(m.bb().b1(3));
    return !(this.dd_1(tmp1_elvis_lhs == null ? 2024 : tmp1_elvis_lhs, toInt(m.bb().b1(2)), toInt(m.bb().b1(1))) == null);
  }
  hd(word, today) {
    if (!get_dayMonth().t9(word))
      return cap(word);
    var day = today + this.id(word, today) | 0;
    var year = this.cd_1(day);
    return this.ed_1(day) + (!(year === this.cd_1(today)) ? ' ' + year : '');
  }
  id(word, today) {
    // Inline function 'kotlin.text.lowercase' call
    // Inline function 'kotlin.js.asDynamic' call
    // Inline function 'kotlin.text.trim' call
    var this_0 = word.toLowerCase();
    var tmp0 = toString_1(trim(isCharSequence(this_0) ? this_0 : THROW_CCE()));
    // Inline function 'kotlin.text.replace' call
    var w = get_spaces().aa(tmp0, ' ');
    if (w === 'today' || w === 'tonight' || w === 'oggi' || w === 'stasera' || w === 'stanotte')
      return 0;
    else if (w === 'tomorrow' || w === 'domani')
      return 1;
    else if (w === 'dopodomani')
      return 2;
    else if (w === 'next week' || contains_0(w, 'settimana'))
      return 7;
    var tmp0_safe_receiver = get_dayMonth().y9(w);
    if (tmp0_safe_receiver == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      var day = toInt(tmp0_safe_receiver.bb().b1(1));
      var month = toInt(tmp0_safe_receiver.bb().b1(2));
      var tmp0_safe_receiver_0 = toIntOrNull(tmp0_safe_receiver.bb().b1(3));
      if (tmp0_safe_receiver_0 == null)
        null;
      else {
        // Inline function 'kotlin.let' call
        var tmp0_elvis_lhs = this.dd_1(tmp0_safe_receiver_0, month, day);
        return (tmp0_elvis_lhs == null ? today : tmp0_elvis_lhs) - today | 0;
      }
      var year = this.cd_1(today);
      var inductionVariable = year;
      var last = year + 4 | 0;
      if (inductionVariable <= last)
        $l$loop: do {
          var at = inductionVariable;
          inductionVariable = inductionVariable + 1 | 0;
          var tmp1_elvis_lhs = this.dd_1(at, month, day);
          var tmp;
          if (tmp1_elvis_lhs == null) {
            continue $l$loop;
          } else {
            tmp = tmp1_elvis_lhs;
          }
          var date = tmp;
          if (date >= today)
            return date - today | 0;
        }
         while (!(at === last));
      return 0;
    }
    var next = get_nextWord().v9(w);
    var tmp_0;
    if (next == null) {
      tmp_0 = w;
    } else {
      // Inline function 'kotlin.text.removeRange' call
      var range = next.ca();
      // Inline function 'kotlin.text.trim' call
      var this_1 = toString_1(removeRange(isCharSequence(w) ? w : THROW_CCE(), range));
      tmp_0 = toString_1(trim(isCharSequence(this_1) ? this_1 : THROW_CCE()));
    }
    var day_0 = tmp_0;
    var tmp_1;
    switch (take_0(day_0, 3)) {
      case 'mon':
      case 'lun':
        tmp_1 = 1;
        break;
      case 'tue':
      case 'mar':
        tmp_1 = 2;
        break;
      case 'wed':
      case 'mer':
        tmp_1 = 3;
        break;
      case 'thu':
      case 'gio':
        tmp_1 = 4;
        break;
      case 'fri':
      case 'ven':
        tmp_1 = 5;
        break;
      case 'sat':
      case 'sab':
        tmp_1 = 6;
        break;
      case 'sun':
      case 'dom':
        tmp_1 = 7;
        break;
      default:
        return 0;
    }
    var dow = tmp_1;
    var ahead = ((dow - dayOfWeek(today) | 0) + 7 | 0) % 7 | 0;
    return !(next == null) && ahead === 0 ? 7 : ahead;
  }
}
class DayPart extends Enum {}
class DayParts {
  constructor(morning, afternoon, evening) {
    this.jd_1 = morning;
    this.kd_1 = afternoon;
    this.ld_1 = evening;
  }
  md(part) {
    var tmp;
    switch (part.s1_1) {
      case 0:
        tmp = this.jd_1;
        break;
      case 1:
        tmp = this.kd_1;
        break;
      case 2:
        tmp = this.ld_1;
        break;
      default:
        noWhenBranchMatchedException();
        break;
    }
    return tmp;
  }
  toString() {
    return 'DayParts(morning=' + this.jd_1 + ', afternoon=' + this.kd_1 + ', evening=' + this.ld_1 + ')';
  }
  hashCode() {
    var result = this.jd_1;
    result = imul_0(result, 31) + this.kd_1 | 0;
    result = imul_0(result, 31) + this.ld_1 | 0;
    return result;
  }
  equals(other) {
    if (this === other)
      return true;
    if (!(other instanceof DayParts))
      return false;
    if (!(this.jd_1 === other.jd_1))
      return false;
    if (!(this.kd_1 === other.kd_1))
      return false;
    if (!(this.ld_1 === other.ld_1))
      return false;
    return true;
  }
}
class ParsedRecurrence {
  constructor(rule, range, weekday) {
    weekday = weekday === VOID ? null : weekday;
    this.nd_1 = rule;
    this.od_1 = range;
    this.pd_1 = weekday;
  }
  qd(today, calendar) {
    var tmp0_safe_receiver = this.pd_1;
    var tmp;
    if (tmp0_safe_receiver == null) {
      tmp = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp = today + calendar.id(tmp0_safe_receiver, today) | 0;
    }
    var tmp1_elvis_lhs = tmp;
    return tmp1_elvis_lhs == null ? this.nd_1.vd(today) : tmp1_elvis_lhs;
  }
  toString() {
    return 'ParsedRecurrence(rule=' + this.nd_1.toString() + ', range=' + this.od_1.toString() + ', weekday=' + this.pd_1 + ')';
  }
  hashCode() {
    var result = this.nd_1.hashCode();
    result = imul_0(result, 31) + this.od_1.hashCode() | 0;
    result = imul_0(result, 31) + (this.pd_1 == null ? 0 : getStringHashCode(this.pd_1)) | 0;
    return result;
  }
  equals(other) {
    if (this === other)
      return true;
    if (!(other instanceof ParsedRecurrence))
      return false;
    if (!this.nd_1.equals(other.nd_1))
      return false;
    if (!this.od_1.equals(other.od_1))
      return false;
    if (!(this.pd_1 == other.pd_1))
      return false;
    return true;
  }
}
class Before {
  constructor(minutes) {
    this.wd_1 = minutes;
  }
  toString() {
    return 'Before(minutes=' + this.wd_1 + ')';
  }
  hashCode() {
    return this.wd_1;
  }
  equals(other) {
    if (this === other)
      return true;
    if (!(other instanceof Before))
      return false;
    if (!(this.wd_1 === other.wd_1))
      return false;
    return true;
  }
}
class At {
  constructor(time) {
    this.xd_1 = time;
  }
  toString() {
    return 'At(time=' + this.xd_1 + ')';
  }
  hashCode() {
    return getNumberHashCode(this.xd_1);
  }
  equals(other) {
    if (this === other)
      return true;
    if (!(other instanceof At))
      return false;
    if (!equals(this.xd_1, other.xd_1))
      return false;
    return true;
  }
}
class TaskMark extends Enum {}
class Companion_9 {
  constructor() {
    Companion_instance_9 = this;
    this.ig_1 = 'mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?';
    this.jg_1 = 'luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica';
    this.kg_1 = 'today|tonight|tomorrow|next week|next\\s+(?:mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?)|(?:il\\s+|la\\s+)?prossim[oa]\\s+(?:luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica)|(?:luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica)\\s+prossim[oa]|mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?|oggi|stasera|stanotte|dopodomani|domani|(?:la\\s+)?prossima\\s+settimana|settimana\\s+prossima|luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica';
    this.lg_1 = '(?<![\\p{L}\\p{N}])';
    this.mg_1 = '(?![\\p{L}\\p{N}])';
    this.ng_1 = 'mattina|pomeriggio|sera|notte';
    this.og_1 = 'morning|afternoon|evening|mattina|pomeriggio|sera';
    this.pg_1 = '(?:[01]?\\d|2[0-3])';
    this.qg_1 = '[0-5]\\d';
    this.rg_1 = '(?:1[0-2]|0?[1-9])(?::[0-5]\\d)?\\s?(?:am|pm)|(?:[01]?\\d|2[0-3]):[0-5]\\d';
    this.sg_1 = '(?:at\\s+)?((?:1[0-2]|0?[1-9])(?::[0-5]\\d)?\\s?(?:am|pm)|(?:[01]?\\d|2[0-3]):[0-5]\\d)|(?:alle|le|ore)(?:\\s+ore)?\\s+([01]?\\d|2[0-3])(?:[:.]([0-5]\\d))?(?:\\s+(?:di|del|della)\\s+(mattina|pomeriggio|sera|notte))?';
    this.tg_1 = mapOf_0([to(1, 'Urgent'), to(2, 'High'), to(3, 'Medium'), to(4, 'None')]);
    this.ug_1 = '(?<![\\p{L}\\p{N}&])&([\\p{L}\\p{N}][\\p{L}\\p{N}_-]*)(?![\\p{L}\\p{N}_-]*;)';
    this.vg_1 = Regex.s9('(?<!\\S);(\\d+\\s?(?:min|m|h|d)\\b|(?:(?:today|tonight|tomorrow|next week|next\\s+(?:mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?)|(?:il\\s+|la\\s+)?prossim[oa]\\s+(?:luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica)|(?:luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica)\\s+prossim[oa]|mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?|oggi|stasera|stanotte|dopodomani|domani|(?:la\\s+)?prossima\\s+settimana|settimana\\s+prossima|luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica|(?<![\\p{N}/])\\d{1,2}/\\d{1,2}(?:/\\d{4})?(?![\\p{N}/]))(?:\\s+(?:morning|afternoon|evening|night|mattina|pomeriggio|sera|notte))?(?:\\s+(?:(?:at|alle(?:\\s+ore)?|ore)\\s+)?\\d{1,2}(?:[:.]\\d{2})?\\s?(?:am|pm)?)?|(?:morning|afternoon|evening|night|mattina|pomeriggio|sera|notte)(?:\\s+(?:(?:at|alle(?:\\s+ore)?|ore)\\s+)?\\d{1,2}(?:[:.]\\d{2})?\\s?(?:am|pm)?)?|(?:(?:at|alle(?:\\s+ore)?|ore)\\s+)?\\d{1,2}(?:[:.]\\d{2})?\\s?(?:am|pm)?)(?![\\p{L}\\p{N}:]))');
    this.wg_1 = Regex.s9('(?<![\\p{L}\\p{N}])(?:by|due|deadline|entro(?:\\s+(?:il|la|lo))?|scadenza)\\s+(?:(today|tonight|tomorrow|next week|next\\s+(?:mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?)|(?:il\\s+|la\\s+)?prossim[oa]\\s+(?:luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica)|(?:luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica)\\s+prossim[oa]|mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?|oggi|stasera|stanotte|dopodomani|domani|(?:la\\s+)?prossima\\s+settimana|settimana\\s+prossima|luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica|(?<![\\p{N}/])\\d{1,2}/\\d{1,2}(?:/\\d{4})?(?![\\p{N}/]))(?:\\s+(morning|afternoon|evening|mattina|pomeriggio|sera))?(?:\\s+(?:(?:at\\s+)?((?:1[0-2]|0?[1-9])(?::[0-5]\\d)?\\s?(?:am|pm)|(?:[01]?\\d|2[0-3]):[0-5]\\d)|(?:alle|le|ore)(?:\\s+ore)?\\s+([01]?\\d|2[0-3])(?:[:.]([0-5]\\d))?(?:\\s+(?:di|del|della)\\s+(mattina|pomeriggio|sera|notte))?))?|(?:at\\s+)?((?:1[0-2]|0?[1-9])(?::[0-5]\\d)?\\s?(?:am|pm)|(?:[01]?\\d|2[0-3]):[0-5]\\d)|(?:alle|le|ore)(?:\\s+ore)?\\s+([01]?\\d|2[0-3])(?:[:.]([0-5]\\d))?(?:\\s+(?:di|del|della)\\s+(mattina|pomeriggio|sera|notte))?)(?![\\p{L}\\p{N}])');
    this.xg_1 = Regex.s9('(?<![\\p{L}\\p{N}])(today|tonight|tomorrow|next week|next\\s+(?:mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?)|(?:il\\s+|la\\s+)?prossim[oa]\\s+(?:luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica)|(?:luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica)\\s+prossim[oa]|mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?|oggi|stasera|stanotte|dopodomani|domani|(?:la\\s+)?prossima\\s+settimana|settimana\\s+prossima|luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica|(?<![\\p{N}/])\\d{1,2}/\\d{1,2}(?:/\\d{4})?(?![\\p{N}/]))(?![\\p{L}\\p{N}])');
    this.yg_1 = Regex.s9('(?<![\\p{L}\\p{N}])(?:by|due|deadline|entro(?:\\s+(?:il|la|lo))?|scadenza)\\s+$');
    this.zg_1 = Regex.s9('\\s+(morning|afternoon|evening|mattina|pomeriggio|sera)(?![\\p{L}\\p{N}])');
    this.ah_1 = Regex.s9('(?<![\\p{L}\\p{N}])(?:(?:this|questa|questo)\\s+(morning|afternoon|evening|mattina|pomeriggio|sera)|(stamattina|stamani))(?![\\p{L}\\p{N}])');
    this.bh_1 = Regex.s9('\\b(?<!:)((?:1[0-2]|0?[1-9])(?::[0-5]\\d)?\\s?(?:am|pm)|(?:[01]?\\d|2[0-3]):[0-5]\\d)\\b');
    this.ch_1 = Regex.s9('(?<![\\p{L}\\p{N}])(?:alle(?:\\s+ore)?|ore)\\s+(\\d{1,2})(?:[:.](\\d{2}))?(?:\\s+(?:di|del|della)\\s+(mattina|pomeriggio|sera|notte))?(?![\\p{L}\\p{N}])');
    this.dh_1 = Regex.s9('(?<!\\S)(!{1,3})(?!\\S)');
    this.eh_1 = Regex.s9('(?<![\\p{L}\\p{N}&])&([\\p{L}\\p{N}][\\p{L}\\p{N}_-]*)(?![\\p{L}\\p{N}_-]*;)');
    this.fh_1 = Regex.s9('#([\\w-]+)');
    this.gh_1 = Regex.s9('(?<!\\S)@([\\p{L}\\p{N}_]+)');
    this.hh_1 = Regex.r9("\\bat\\s+(?!\\d|today|tomorrow|tonight)(?:the\\s+)?(?!(?:the|a|an|at|in|on|by|to)\\b)([a-z][\\w'-]*)", RegexOption_IGNORE_CASE_getInstance());
    this.ih_1 = Regex.s9('(?<![\\p{L}\\p{N}])(?:starting|from|a partire da|da)\\s+$');
    this.jh_1 = Regex.s9('\\bat\\s+$');
    this.kh_1 = Regex.s9('\\s+');
  }
}
class sam$kotlin_Comparator$0_0 {
  constructor(function_0) {
    this.lh_1 = function_0;
  }
  eb(a, b) {
    return this.lh_1(a, b);
  }
  compare(a, b) {
    return this.eb(a, b);
  }
  b2() {
    return this.lh_1;
  }
  equals(other) {
    var tmp;
    if (!(other == null) ? isInterface(other, Comparator) : false) {
      var tmp_0;
      if (!(other == null) ? isInterface(other, FunctionAdapter) : false) {
        tmp_0 = equals(this.b2(), other.b2());
      } else {
        tmp_0 = false;
      }
      tmp = tmp_0;
    } else {
      tmp = false;
    }
    return tmp;
  }
  hashCode() {
    return hashCode_0(this.b2());
  }
}
class TaskParse {
  constructor(src, places, now, calendar, dayParts) {
    Companion_getInstance_9();
    places = places === VOID ? emptyList() : places;
    this.yd_1 = src;
    this.zd_1 = calendar;
    this.ae_1 = dayParts;
    this.be_1 = dayOfMoment(now);
    this.ce_1 = findDuration(this.yd_1);
    var tmp = this;
    var tmp0_safe_receiver = this.ce_1;
    tmp.de_1 = tmp0_safe_receiver == null ? null : tmp0_safe_receiver.ob_1;
    var tmp_0 = this;
    var tmp0_safe_receiver_0 = this.ce_1;
    tmp_0.ee_1 = tmp0_safe_receiver_0 == null ? null : tmp0_safe_receiver_0.pb_1;
    var tmp_1 = this;
    // Inline function 'kotlin.text.lowercase' call
    // Inline function 'kotlin.js.asDynamic' call
    // Inline function 'kotlin.let' call
    var l = this.yd_1.toLowerCase();
    var tmp0_safe_receiver_1 = this.ee_1;
    var tmp_2;
    if (tmp0_safe_receiver_1 == null) {
      tmp_2 = null;
    } else {
      // Inline function 'kotlin.let' call
      // Inline function 'kotlin.text.replaceRange' call
      var replacement = repeat(' ', count(tmp0_safe_receiver_1));
      tmp_2 = toString_1(replaceRange(isCharSequence(l) ? l : THROW_CCE(), tmp0_safe_receiver_1, replacement));
    }
    var tmp1_elvis_lhs = tmp_2;
    tmp_1.fe_1 = tmp1_elvis_lhs == null ? l : tmp1_elvis_lhs;
    this.ge_1 = parseRecurrence(this.yd_1);
    var tmp_3 = this;
    var tmp0_safe_receiver_2 = this.ge_1;
    tmp_3.he_1 = tmp0_safe_receiver_2 == null ? null : tmp0_safe_receiver_2.nd_1;
    var tmp_4 = this;
    var tmp0_safe_receiver_3 = this.ge_1;
    var tmp_5;
    if (tmp0_safe_receiver_3 == null) {
      tmp_5 = null;
    } else {
      // Inline function 'kotlin.let' call
      var tmp0 = this.fe_1;
      var tmp2 = tmp0_safe_receiver_3.od_1;
      // Inline function 'kotlin.text.replaceRange' call
      var replacement_0 = repeat(' ', count(tmp0_safe_receiver_3.od_1));
      tmp_5 = toString_1(replaceRange(isCharSequence(tmp0) ? tmp0 : THROW_CCE(), tmp2, replacement_0));
    }
    var tmp1_elvis_lhs_0 = tmp_5;
    tmp_4.ie_1 = tmp1_elvis_lhs_0 == null ? this.fe_1 : tmp1_elvis_lhs_0;
    var tmp_6 = this;
    var tmp_7 = Companion_getInstance_9().vg_1.x9(this.ie_1);
    tmp_6.je_1 = toList_0(mapNotNull(tmp_7, TaskParse$validReminders$lambda(now, this)));
    var tmp_8 = this;
    // Inline function 'kotlin.collections.map' call
    var this_0 = this.je_1;
    // Inline function 'kotlin.collections.mapTo' call
    var destination = ArrayList.a1(collectionSizeOrDefault(this_0, 10));
    var _iterator__ex2g4s = this_0.w();
    while (_iterator__ex2g4s.x()) {
      var item = _iterator__ex2g4s.y();
      var tmp$ret$12 = item.ob_1;
      destination.v(tmp$ret$12);
    }
    tmp_8.ke_1 = destination;
    var tmp_9 = this;
    var tmp0_0 = this.ke_1;
    // Inline function 'kotlin.collections.fold' call
    var accumulator = this.ie_1;
    var _iterator__ex2g4s_0 = tmp0_0.w();
    while (_iterator__ex2g4s_0.x()) {
      var element = _iterator__ex2g4s_0.y();
      var tmp0_1 = accumulator;
      var tmp2_0 = element.ca();
      // Inline function 'kotlin.text.replaceRange' call
      var replacement_1 = repeat(' ', element.n1().length);
      accumulator = toString_1(replaceRange(isCharSequence(tmp0_1) ? tmp0_1 : THROW_CCE(), tmp2_0, replacement_1));
    }
    tmp_9.le_1 = accumulator;
    var tmp_10 = this;
    var tmp0_2 = Companion_getInstance_9().wg_1.x9(this.le_1);
    var tmp$ret$16;
    $l$block: {
      // Inline function 'kotlin.sequences.firstOrNull' call
      var _iterator__ex2g4s_1 = tmp0_2.w();
      while (_iterator__ex2g4s_1.x()) {
        var element_0 = _iterator__ex2g4s_1.y();
        if (this.zd_1.gd(element_0.bb().b1(1))) {
          tmp$ret$16 = element_0;
          break $l$block;
        }
      }
      tmp$ret$16 = null;
    }
    tmp_10.me_1 = tmp$ret$16;
    var tmp_11 = this;
    var tmp0_safe_receiver_4 = this.me_1;
    var tmp1_safe_receiver = tmp0_safe_receiver_4 == null ? null : tmp0_safe_receiver_4.bb();
    var tmp_12;
    if (tmp1_safe_receiver == null) {
      tmp_12 = null;
    } else {
      // Inline function 'kotlin.let' call
      var tmp0_elvis_lhs = dayPartOf(tmp1_safe_receiver.b1(2));
      var part = tmp0_elvis_lhs == null ? dayPartOf(tmp1_safe_receiver.b1(1)) : tmp0_elvis_lhs;
      var tmp_13;
      // Inline function 'kotlin.text.isNotEmpty' call
      var this_1 = tmp1_safe_receiver.b1(1);
      if (charSequenceLength(this_1) > 0) {
        tmp_13 = tmp1_safe_receiver.l1(3, 7);
      } else {
        tmp_13 = tmp1_safe_receiver.l1(7, 11);
      }
      var t = tmp_13;
      var tmp_14;
      // Inline function 'kotlin.text.isNotEmpty' call
      var this_2 = t.b1(0);
      if (charSequenceLength(this_2) > 0) {
        tmp_14 = inPart(t.b1(0), part);
      } else {
        // Inline function 'kotlin.text.isNotEmpty' call
        var this_3 = t.b1(1);
        if (charSequenceLength(this_3) > 0) {
          var tmp_15 = toInt(t.b1(1));
          var tmp_16 = toIntOrNull(t.b1(2));
          // Inline function 'kotlin.text.ifEmpty' call
          var this_4 = t.b1(3);
          var tmp_17;
          // Inline function 'kotlin.text.isEmpty' call
          if (charSequenceLength(this_4) === 0) {
            tmp_17 = null;
          } else {
            tmp_17 = this_4;
          }
          var tmp1_elvis_lhs_1 = tmp_17;
          var tmp_18;
          if (tmp1_elvis_lhs_1 == null) {
            var tmp_19;
            if (part == null) {
              tmp_19 = null;
            } else {
              // Inline function 'kotlin.let' call
              tmp_19 = italianPart(part);
            }
            tmp_18 = tmp_19;
          } else {
            tmp_18 = tmp1_elvis_lhs_1;
          }
          tmp_14 = italianTime(tmp_15, tmp_16, tmp_18);
        } else {
          var tmp_20;
          if (part == null) {
            tmp_20 = null;
          } else {
            // Inline function 'kotlin.let' call
            tmp_20 = hhmm(this.ae_1.md(part));
          }
          tmp_14 = tmp_20;
        }
      }
      tmp_12 = tmp_14;
    }
    tmp_11.ne_1 = tmp_12;
    var tmp_21 = this;
    var tmp0_safe_receiver_5 = this.me_1;
    var tmp_22;
    if (tmp0_safe_receiver_5 == null) {
      tmp_22 = null;
    } else {
      // Inline function 'kotlin.let' call
      var tmp0_3 = this.le_1;
      var tmp2_1 = tmp0_safe_receiver_5.ca();
      // Inline function 'kotlin.text.replaceRange' call
      var replacement_2 = repeat(' ', tmp0_safe_receiver_5.n1().length);
      tmp_22 = toString_1(replaceRange(isCharSequence(tmp0_3) ? tmp0_3 : THROW_CCE(), tmp2_1, replacement_2));
    }
    var tmp1_elvis_lhs_2 = tmp_22;
    tmp_21.oe_1 = tmp1_elvis_lhs_2 == null ? this.le_1 : tmp1_elvis_lhs_2;
    var tmp_23 = this;
    var tmp0_4 = Companion_getInstance_9().xg_1.x9(this.oe_1);
    var tmp$ret$33;
    $l$block_0: {
      // Inline function 'kotlin.sequences.firstOrNull' call
      var _iterator__ex2g4s_2 = tmp0_4.w();
      while (_iterator__ex2g4s_2.x()) {
        var element_1 = _iterator__ex2g4s_2.y();
        if (this.zd_1.gd(element_1.bb().b1(1)) && !Companion_getInstance_9().yg_1.u9(take_0(this.oe_1, element_1.ca().qc_1))) {
          tmp$ret$33 = element_1;
          break $l$block_0;
        }
      }
      tmp$ret$33 = null;
    }
    tmp_23.pe_1 = tmp$ret$33;
    var tmp_24 = this;
    // Inline function 'kotlin.run' call
    var tmp0_safe_receiver_6 = this.pe_1;
    var tmp_25;
    if (tmp0_safe_receiver_6 == null) {
      tmp_25 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_25 = Companion_getInstance_9().zg_1.z9(this.oe_1, tmp0_safe_receiver_6.ca().rc_1 + 1 | 0);
    }
    var tmp1_elvis_lhs_3 = tmp_25;
    var tmp_26;
    if (tmp1_elvis_lhs_3 == null) {
      var tmp2_safe_receiver = this.ge_1;
      var tmp_27;
      if (tmp2_safe_receiver == null) {
        tmp_27 = null;
      } else {
        // Inline function 'kotlin.let' call
        tmp_27 = Companion_getInstance_9().zg_1.z9(this.oe_1, tmp2_safe_receiver.od_1.rc_1 + 1 | 0);
      }
      tmp_26 = tmp_27;
    } else {
      tmp_26 = tmp1_elvis_lhs_3;
    }
    var tmp3_elvis_lhs = tmp_26;
    tmp_24.qe_1 = tmp3_elvis_lhs == null ? this.pe_1 == null ? Companion_getInstance_9().ah_1.v9(this.oe_1) : null : tmp3_elvis_lhs;
    var tmp_28 = this;
    var tmp0_safe_receiver_7 = this.qe_1;
    var tmp_29;
    if (tmp0_safe_receiver_7 == null) {
      tmp_29 = null;
    } else {
      // Inline function 'kotlin.let' call
      var tmp0_elvis_lhs_0 = dayPartOf(tmp0_safe_receiver_7.bb().b1(1));
      tmp_29 = tmp0_elvis_lhs_0 == null ? dayPartOf(getOrNull(tmp0_safe_receiver_7.bb(), 2)) : tmp0_elvis_lhs_0;
    }
    var tmp1_elvis_lhs_4 = tmp_29;
    var tmp_30;
    if (tmp1_elvis_lhs_4 == null) {
      var tmp2_safe_receiver_0 = this.pe_1;
      var tmp3_safe_receiver = tmp2_safe_receiver_0 == null ? null : tmp2_safe_receiver_0.bb();
      tmp_30 = dayPartOf(tmp3_safe_receiver == null ? null : tmp3_safe_receiver.b1(1));
    } else {
      tmp_30 = tmp1_elvis_lhs_4;
    }
    tmp_28.re_1 = tmp_30;
    this.se_1 = Companion_getInstance_9().bh_1.v9(this.oe_1);
    this.te_1 = Companion_getInstance_9().ch_1.v9(this.oe_1);
    var tmp_31 = this;
    var tmp0_safe_receiver_8 = this.te_1;
    var tmp_32;
    if (tmp0_safe_receiver_8 == null) {
      tmp_32 = null;
    } else {
      // Inline function 'kotlin.let' call
      var tmp_33 = toInt(tmp0_safe_receiver_8.bb().b1(1));
      var tmp_34 = toIntOrNull(tmp0_safe_receiver_8.bb().b1(2));
      // Inline function 'kotlin.text.ifEmpty' call
      var this_5 = tmp0_safe_receiver_8.bb().b1(3);
      var tmp_35;
      // Inline function 'kotlin.text.isEmpty' call
      if (charSequenceLength(this_5) === 0) {
        tmp_35 = null;
      } else {
        tmp_35 = this_5;
      }
      var tmp0_elvis_lhs_1 = tmp_35;
      var tmp_36;
      if (tmp0_elvis_lhs_1 == null) {
        var tmp1_safe_receiver_0 = this.re_1;
        var tmp_37;
        if (tmp1_safe_receiver_0 == null) {
          tmp_37 = null;
        } else {
          // Inline function 'kotlin.let' call
          tmp_37 = italianPart(tmp1_safe_receiver_0);
        }
        tmp_36 = tmp_37;
      } else {
        tmp_36 = tmp0_elvis_lhs_1;
      }
      tmp_32 = italianTime(tmp_33, tmp_34, tmp_36);
    }
    tmp_31.ue_1 = tmp_32;
    this.ve_1 = (!(this.ue_1 == null) && (this.se_1 == null || ensureNotNull(this.te_1).ca().qc_1 <= this.se_1.ca().qc_1));
    this.we_1 = this.ve_1 ? this.te_1 : this.se_1;
    this.xe_1 = Companion_getInstance_9().dh_1.v9(this.fe_1);
    this.ye_1 = Companion_getInstance_9().eh_1.v9(this.yd_1);
    this.ze_1 = toList_0(Companion_getInstance_9().fh_1.x9(this.yd_1));
    this.af_1 = Companion_getInstance_9().gh_1.v9(this.yd_1);
    var tmp_38 = this;
    // Inline function 'kotlin.collections.filter' call
    // Inline function 'kotlin.collections.filterTo' call
    var destination_0 = ArrayList.u();
    var _iterator__ex2g4s_3 = places.w();
    while (_iterator__ex2g4s_3.x()) {
      var element_2 = _iterator__ex2g4s_3.y();
      // Inline function 'kotlin.text.isNotBlank' call
      if (!isBlank(element_2)) {
        destination_0.v(element_2);
      }
    }
    // Inline function 'kotlin.collections.sortedByDescending' call
    // Inline function 'kotlin.comparisons.compareByDescending' call
    var tmp_39 = TaskParse$knownLoc$lambda;
    var tmp$ret$55 = new sam$kotlin_Comparator$0_0(tmp_39);
    // Inline function 'kotlin.takeIf' call
    var this_6 = sortedWith(destination_0, tmp$ret$55);
    var tmp_40;
    // Inline function 'kotlin.collections.isNotEmpty' call
    if (!this_6.e1()) {
      tmp_40 = this_6;
    } else {
      tmp_40 = null;
    }
    var tmp0_safe_receiver_9 = tmp_40;
    var tmp_41;
    if (tmp0_safe_receiver_9 == null) {
      tmp_41 = null;
    } else {
      // Inline function 'kotlin.let' call
      var tmp0_safe_receiver_10 = Regex.r9("(?<![\\p{L}\\p{N}])(?:(?:at|in|a|al|alla|allo|presso)\\s+|all')(?:the\\s+)?(" + joinToString_0(tmp0_safe_receiver_9, '|', VOID, VOID, VOID, VOID, TaskParse$knownLoc$lambda_0) + ')(?![\\p{L}\\p{N}])', RegexOption_IGNORE_CASE_getInstance()).v9(this.yd_1);
      var tmp_42;
      if (tmp0_safe_receiver_10 == null) {
        tmp_42 = null;
      } else {
        // Inline function 'kotlin.let' call
        var tmp$ret$63;
        $l$block_1: {
          // Inline function 'kotlin.collections.first' call
          var _iterator__ex2g4s_4 = tmp0_safe_receiver_9.w();
          while (_iterator__ex2g4s_4.x()) {
            var element_3 = _iterator__ex2g4s_4.y();
            // Inline function 'kotlin.text.trim' call
            var tmp$ret$65 = toString_1(trim(isCharSequence(element_3) ? element_3 : THROW_CCE()));
            if (equals_0(tmp$ret$65, tmp0_safe_receiver_10.bb().b1(1), true)) {
              tmp$ret$63 = element_3;
              break $l$block_1;
            }
          }
          throw NoSuchElementException.k('Collection contains no element matching the predicate.');
        }
        // Inline function 'kotlin.text.trim' call
        var this_7 = tmp$ret$63;
        var tmp$ret$66 = toString_1(trim(isCharSequence(this_7) ? this_7 : THROW_CCE()));
        tmp_42 = to(tmp0_safe_receiver_10, tmp$ret$66);
      }
      tmp_41 = tmp_42;
    }
    tmp_38.bf_1 = tmp_41;
    var tmp_43 = this;
    var tmp0_safe_receiver_11 = this.bf_1;
    var tmp1_elvis_lhs_5 = tmp0_safe_receiver_11 == null ? null : tmp0_safe_receiver_11.ob_1;
    tmp_43.cf_1 = tmp1_elvis_lhs_5 == null ? Companion_getInstance_9().hh_1.v9(this.yd_1) : tmp1_elvis_lhs_5;
    this.df_1 = !(this.pe_1 == null) || !(this.we_1 == null) || !(this.he_1 == null) || !(this.qe_1 == null);
    var tmp_44 = this;
    var tmp0_safe_receiver_12 = this.pe_1;
    var tmp1_safe_receiver_1 = tmp0_safe_receiver_12 == null ? null : tmp0_safe_receiver_12.bb();
    tmp_44.ef_1 = tmp1_safe_receiver_1 == null ? null : tmp1_safe_receiver_1.b1(1);
    var tmp_45 = this;
    var tmp_46;
    if (this.ve_1) {
      tmp_46 = this.ue_1;
    } else {
      var tmp0_safe_receiver_13 = this.se_1;
      var tmp1_safe_receiver_2 = tmp0_safe_receiver_13 == null ? null : tmp0_safe_receiver_13.bb();
      var tmp2_safe_receiver_1 = tmp1_safe_receiver_2 == null ? null : tmp1_safe_receiver_2.b1(1);
      var tmp_47;
      if (tmp2_safe_receiver_1 == null) {
        tmp_47 = null;
      } else {
        // Inline function 'kotlin.let' call
        tmp_47 = inPart(tmp2_safe_receiver_1, this.re_1);
      }
      tmp_46 = tmp_47;
    }
    var tmp3_elvis_lhs_0 = tmp_46;
    var tmp_48;
    if (tmp3_elvis_lhs_0 == null) {
      var tmp4_safe_receiver = this.re_1;
      var tmp_49;
      if (tmp4_safe_receiver == null) {
        tmp_49 = null;
      } else {
        // Inline function 'kotlin.let' call
        tmp_49 = hhmm(this.ae_1.md(tmp4_safe_receiver));
      }
      tmp_48 = tmp_49;
    } else {
      tmp_48 = tmp3_elvis_lhs_0;
    }
    tmp_45.ff_1 = tmp_48;
    var tmp_50 = this;
    var tmp0_safe_receiver_14 = this.ge_1;
    var tmp1_safe_receiver_3 = tmp0_safe_receiver_14 == null ? null : tmp0_safe_receiver_14.qd(this.be_1, this.zd_1);
    var tmp_51;
    if (tmp1_safe_receiver_3 == null) {
      tmp_51 = null;
    } else {
      // Inline function 'kotlin.takeIf' call
      var tmp_52;
      if (!(tmp1_safe_receiver_3 === this.be_1)) {
        tmp_52 = tmp1_safe_receiver_3;
      } else {
        tmp_52 = null;
      }
      tmp_51 = tmp_52;
    }
    var tmp2_safe_receiver_2 = tmp_51;
    var tmp_53;
    if (tmp2_safe_receiver_2 == null) {
      tmp_53 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_53 = this.zd_1.fd_1(tmp2_safe_receiver_2);
    }
    tmp_50.gf_1 = tmp_53;
    var tmp_54 = this;
    var tmp_55;
    if (this.df_1) {
      var tmp0_safe_receiver_15 = this.ef_1;
      var tmp_56;
      if (tmp0_safe_receiver_15 == null) {
        tmp_56 = null;
      } else {
        // Inline function 'kotlin.let' call
        tmp_56 = this.zd_1.hd(tmp0_safe_receiver_15, this.be_1);
      }
      var tmp1_elvis_lhs_6 = tmp_56;
      var tmp2_elvis_lhs = tmp1_elvis_lhs_6 == null ? this.gf_1 : tmp1_elvis_lhs_6;
      tmp_55 = joinToString_0(listOfNotNull([tmp2_elvis_lhs == null ? 'Today' : tmp2_elvis_lhs, this.ff_1]), ' \xB7 ');
    } else {
      tmp_55 = '';
    }
    tmp_54.hf_1 = tmp_55;
    var tmp_57 = this;
    var tmp0_safe_receiver_16 = this.xe_1;
    var tmp1_safe_receiver_4 = tmp0_safe_receiver_16 == null ? null : tmp0_safe_receiver_16.bb();
    var tmp2_safe_receiver_3 = tmp1_safe_receiver_4 == null ? null : tmp1_safe_receiver_4.b1(1);
    var tmp_58;
    if (tmp2_safe_receiver_3 == null) {
      tmp_58 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_58 = 4 - tmp2_safe_receiver_3.length | 0;
    }
    tmp_57.if_1 = tmp_58;
    var tmp_59 = this;
    var tmp0_safe_receiver_17 = this.if_1;
    var tmp_60;
    if (tmp0_safe_receiver_17 == null) {
      tmp_60 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_60 = prioLabel(tmp0_safe_receiver_17);
    }
    var tmp1_elvis_lhs_7 = tmp_60;
    tmp_59.jf_1 = tmp1_elvis_lhs_7 == null ? '' : tmp1_elvis_lhs_7;
    var tmp_61 = this;
    var tmp0_safe_receiver_18 = this.ye_1;
    var tmp1_safe_receiver_5 = tmp0_safe_receiver_18 == null ? null : tmp0_safe_receiver_18.bb();
    tmp_61.kf_1 = tmp1_safe_receiver_5 == null ? null : tmp1_safe_receiver_5.b1(1);
    var tmp_62 = this;
    // Inline function 'kotlin.collections.map' call
    var this_8 = this.ze_1;
    // Inline function 'kotlin.collections.mapTo' call
    var destination_1 = ArrayList.a1(collectionSizeOrDefault(this_8, 10));
    var _iterator__ex2g4s_5 = this_8.w();
    while (_iterator__ex2g4s_5.x()) {
      var item_0 = _iterator__ex2g4s_5.y();
      var tmp$ret$82 = item_0.bb().b1(1);
      destination_1.v(tmp$ret$82);
    }
    tmp_62.lf_1 = capTags(destination_1);
    var tmp_63 = this;
    // Inline function 'kotlin.collections.map' call
    var this_9 = this.ze_1;
    // Inline function 'kotlin.collections.mapTo' call
    var destination_2 = ArrayList.a1(collectionSizeOrDefault(this_9, 10));
    var _iterator__ex2g4s_6 = this_9.w();
    while (_iterator__ex2g4s_6.x()) {
      var item_1 = _iterator__ex2g4s_6.y();
      var tmp$ret$85 = item_1.bb().b1(1);
      destination_2.v(tmp$ret$85);
    }
    // Inline function 'kotlin.collections.filter' call
    // Inline function 'kotlin.collections.filterTo' call
    var destination_3 = ArrayList.u();
    var _iterator__ex2g4s_7 = destination_2.w();
    while (_iterator__ex2g4s_7.x()) {
      var element_4 = _iterator__ex2g4s_7.y();
      // Inline function 'kotlin.text.isNotEmpty' call
      if (charSequenceLength(element_4) > 0) {
        destination_3.v(element_4);
      }
    }
    // Inline function 'kotlin.collections.distinctBy' call
    var set = HashSet.w5();
    var list = ArrayList.u();
    var _iterator__ex2g4s_8 = destination_3.w();
    while (_iterator__ex2g4s_8.x()) {
      var e = _iterator__ex2g4s_8.y();
      // Inline function 'kotlin.text.lowercase' call
      // Inline function 'kotlin.js.asDynamic' call
      var key = e.toLowerCase();
      if (set.v(key)) {
        list.v(e);
      }
    }
    tmp_63.mf_1 = list;
    this.nf_1 = this.lf_1.e1() ? '' : '#' + this.lf_1.b1(0) + (this.lf_1.z() > 1 ? ' +' + (this.lf_1.z() - 1 | 0) : '');
    var tmp_64 = this;
    var tmp0_safe_receiver_19 = this.af_1;
    var tmp1_safe_receiver_6 = tmp0_safe_receiver_19 == null ? null : tmp0_safe_receiver_19.bb();
    tmp_64.of_1 = tmp1_safe_receiver_6 == null ? null : tmp1_safe_receiver_6.b1(1);
    var tmp_65 = this;
    var tmp0_safe_receiver_20 = this.of_1;
    var tmp_66;
    if (tmp0_safe_receiver_20 == null) {
      tmp_66 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_66 = '@' + cap(tmp0_safe_receiver_20);
    }
    var tmp1_elvis_lhs_8 = tmp_66;
    tmp_65.pf_1 = tmp1_elvis_lhs_8 == null ? '' : tmp1_elvis_lhs_8;
    this.qf_1 = !(this.me_1 == null);
    var tmp_67 = this;
    var tmp0_safe_receiver_21 = this.me_1;
    var tmp1_safe_receiver_7 = tmp0_safe_receiver_21 == null ? null : tmp0_safe_receiver_21.bb();
    var tmp2_safe_receiver_4 = tmp1_safe_receiver_7 == null ? null : tmp1_safe_receiver_7.b1(1);
    var tmp_68;
    if (tmp2_safe_receiver_4 == null) {
      tmp_68 = null;
    } else {
      // Inline function 'kotlin.text.ifEmpty' call
      var tmp_69;
      // Inline function 'kotlin.text.isEmpty' call
      if (charSequenceLength(tmp2_safe_receiver_4) === 0) {
        tmp_69 = null;
      } else {
        tmp_69 = tmp2_safe_receiver_4;
      }
      tmp_68 = tmp_69;
    }
    tmp_67.rf_1 = tmp_68;
    var tmp_70 = this;
    var tmp0_elvis_lhs_2 = this.rf_1;
    var tmp_71;
    if (tmp0_elvis_lhs_2 == null) {
      // Inline function 'kotlin.takeIf' call
      var this_10 = this.ef_1;
      var tmp_72;
      if (this.qf_1) {
        tmp_72 = this_10;
      } else {
        tmp_72 = null;
      }
      tmp_71 = tmp_72;
    } else {
      tmp_71 = tmp0_elvis_lhs_2;
    }
    tmp_70.sf_1 = tmp_71;
    var tmp_73 = this;
    var tmp_74;
    if (this.qf_1) {
      var tmp0_safe_receiver_22 = this.sf_1;
      var tmp1_elvis_lhs_9 = tmp0_safe_receiver_22 == null ? null : cap(tmp0_safe_receiver_22);
      tmp_74 = joinToString_0(listOfNotNull([tmp1_elvis_lhs_9 == null ? 'Today' : tmp1_elvis_lhs_9, this.ne_1]), ' \xB7 ');
    } else {
      tmp_74 = '';
    }
    tmp_73.tf_1 = tmp_74;
    var tmp_75 = this;
    var tmp_76;
    if (this.qf_1) {
      var tmp0_safe_receiver_23 = this.sf_1;
      var tmp_77;
      if (tmp0_safe_receiver_23 == null) {
        tmp_77 = null;
      } else {
        // Inline function 'kotlin.let' call
        tmp_77 = this.zd_1.id(tmp0_safe_receiver_23, this.be_1);
      }
      var tmp1_elvis_lhs_10 = tmp_77;
      tmp_76 = this.be_1 + (tmp1_elvis_lhs_10 == null ? 0 : tmp1_elvis_lhs_10) | 0;
    } else {
      tmp_76 = null;
    }
    tmp_75.uf_1 = tmp_76;
    var tmp_78 = this;
    // Inline function 'kotlin.collections.map' call
    var this_11 = this.je_1;
    // Inline function 'kotlin.collections.mapTo' call
    var destination_4 = ArrayList.a1(collectionSizeOrDefault(this_11, 10));
    var _iterator__ex2g4s_9 = this_11.w();
    while (_iterator__ex2g4s_9.x()) {
      var item_2 = _iterator__ex2g4s_9.y();
      var tmp$ret$105 = item_2.pb_1;
      destination_4.v(tmp$ret$105);
    }
    tmp_78.vf_1 = destination_4;
    var tmp_79 = this;
    var tmp0_safe_receiver_24 = this.cf_1;
    var tmp1_safe_receiver_8 = tmp0_safe_receiver_24 == null ? null : tmp0_safe_receiver_24.bb();
    tmp_79.wf_1 = tmp1_safe_receiver_8 == null ? null : tmp1_safe_receiver_8.b1(1);
    var tmp_80 = this;
    var tmp0_safe_receiver_25 = this.bf_1;
    var tmp1_elvis_lhs_11 = tmp0_safe_receiver_25 == null ? null : tmp0_safe_receiver_25.pb_1;
    var tmp_81;
    if (tmp1_elvis_lhs_11 == null) {
      var tmp2_safe_receiver_5 = this.wf_1;
      tmp_81 = tmp2_safe_receiver_5 == null ? null : cap(tmp2_safe_receiver_5);
    } else {
      tmp_81 = tmp1_elvis_lhs_11;
    }
    var tmp3_elvis_lhs_1 = tmp_81;
    tmp_80.xf_1 = tmp3_elvis_lhs_1 == null ? '' : tmp3_elvis_lhs_1;
    var tmp_82 = this;
    // Inline function 'kotlin.collections.buildList' call
    // Inline function 'kotlin.collections.buildListInternal' call
    // Inline function 'kotlin.apply' call
    var this_12 = ArrayList.u();
    if (this.df_1) {
      this_12.v(this.hf_1);
    }
    var tmp0_safe_receiver_26 = this.de_1;
    if (tmp0_safe_receiver_26 == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      this_12.v(durationLabel(tmp0_safe_receiver_26));
    }
    var tmp1_safe_receiver_9 = this.he_1;
    if (tmp1_safe_receiver_9 == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      this_12.v(tmp1_safe_receiver_9.nh());
    }
    if (this.qf_1) {
      this_12.v('Deadline ' + this.tf_1);
    }
    if (!(this.if_1 == null)) {
      this_12.v(this.jf_1);
    }
    if (!(this.kf_1 == null)) {
      this_12.v('&' + this.kf_1);
    }
    // Inline function 'kotlin.collections.isNotEmpty' call
    if (!this.lf_1.e1()) {
      this_12.v(this.nf_1);
    }
    if (!(this.of_1 == null)) {
      this_12.v(this.pf_1);
    }
    if (!(this.wf_1 == null)) {
      this_12.v(this.xf_1);
    }
    // Inline function 'kotlin.collections.forEach' call
    var _iterator__ex2g4s_10 = this.vf_1.w();
    while (_iterator__ex2g4s_10.x()) {
      var element_5 = _iterator__ex2g4s_10.y();
      // Inline function 'kotlin.text.replaceFirstChar' call
      var this_13 = reminderLabel(element_5, this.be_1, this.zd_1);
      var tmp_83;
      // Inline function 'kotlin.text.isNotEmpty' call
      if (charSequenceLength(this_13) > 0) {
        // Inline function 'kotlin.text.lowercase' call
        var this_14 = charCodeAt(this_13, 0);
        // Inline function 'kotlin.js.asDynamic' call
        // Inline function 'kotlin.js.unsafeCast' call
        var tmp$ret$119 = toString(this_14).toLowerCase();
        tmp_83 = toString_1(tmp$ret$119) + substring_0(this_13, 1);
      } else {
        tmp_83 = this_13;
      }
      var tmp$ret$117 = tmp_83;
      this_12.v('Remind ' + tmp$ret$117);
    }
    tmp_82.yf_1 = this_12.h4();
    var tmp_84 = this;
    var tmp0_safe_receiver_27 = this.pe_1;
    var tmp_85;
    if (tmp0_safe_receiver_27 == null) {
      tmp_85 = null;
    } else {
      // Inline function 'kotlin.let' call
      var before = this.ge_1 == null ? null : Companion_getInstance_9().ih_1.v9(substring(this.fe_1, 0, tmp0_safe_receiver_27.ca().qc_1));
      var tmp1_safe_receiver_10 = before == null ? null : before.ca();
      var tmp2_elvis_lhs_0 = tmp1_safe_receiver_10 == null ? null : tmp1_safe_receiver_10.qc_1;
      tmp_85 = numberRangeToNumber(tmp2_elvis_lhs_0 == null ? tmp0_safe_receiver_27.ca().qc_1 : tmp2_elvis_lhs_0, tmp0_safe_receiver_27.ca().rc_1);
    }
    tmp_84.zf_1 = tmp_85;
    var tmp_86 = this;
    var tmp_87;
    if (this.ve_1) {
      var tmp0_safe_receiver_28 = this.te_1;
      tmp_87 = tmp0_safe_receiver_28 == null ? null : tmp0_safe_receiver_28.ca();
    } else {
      var tmp1_safe_receiver_11 = this.we_1;
      var tmp_88;
      if (tmp1_safe_receiver_11 == null) {
        tmp_88 = null;
      } else {
        // Inline function 'kotlin.let' call
        var before_0 = Companion_getInstance_9().jh_1.v9(substring(this.fe_1, 0, tmp1_safe_receiver_11.ca().qc_1));
        var tmp1_safe_receiver_12 = before_0 == null ? null : before_0.ca();
        var tmp2_elvis_lhs_1 = tmp1_safe_receiver_12 == null ? null : tmp1_safe_receiver_12.qc_1;
        tmp_88 = numberRangeToNumber(tmp2_elvis_lhs_1 == null ? tmp1_safe_receiver_11.ca().qc_1 : tmp2_elvis_lhs_1, tmp1_safe_receiver_11.ca().rc_1);
      }
      tmp_87 = tmp_88;
    }
    tmp_86.ag_1 = tmp_87;
    var tmp_89 = this;
    tmp_89.bg_1 = lazy(TaskParse$marks$delegate$lambda(this));
    var tmp_90 = this;
    var tmp0_safe_receiver_29 = this.qe_1;
    var tmp_91;
    if (tmp0_safe_receiver_29 == null) {
      tmp_91 = null;
    } else {
      // Inline function 'kotlin.let' call
      // Inline function 'kotlin.text.ifEmpty' call
      var this_15 = tmp0_safe_receiver_29.bb().b1(1);
      var tmp_92;
      // Inline function 'kotlin.text.isEmpty' call
      if (charSequenceLength(this_15) === 0) {
        tmp_92 = 'mattina';
      } else {
        tmp_92 = this_15;
      }
      tmp_91 = tmp_92;
    }
    tmp_90.cg_1 = tmp_91;
    var tmp_93 = this;
    var tmp0_safe_receiver_30 = this.qe_1;
    var tmp_94;
    if (tmp0_safe_receiver_30 == null) {
      tmp_94 = null;
    } else {
      // Inline function 'kotlin.takeIf' call
      var tmp_95;
      if (!(this.ge_1 == null) && tmp0_safe_receiver_30.ca().qc_1 === (this.ge_1.od_1.rc_1 + 1 | 0)) {
        tmp_95 = tmp0_safe_receiver_30;
      } else {
        tmp_95 = null;
      }
      tmp_94 = tmp_95;
    }
    tmp_93.dg_1 = tmp_94;
    var tmp_96 = this;
    var tmp0_safe_receiver_31 = this.ge_1;
    var tmp_97 = tmp0_safe_receiver_31 == null ? null : tmp0_safe_receiver_31.od_1;
    var tmp1_safe_receiver_13 = this.me_1;
    var tmp_98 = tmp1_safe_receiver_13 == null ? null : tmp1_safe_receiver_13.ca();
    var tmp2_safe_receiver_6 = this.qe_1;
    var tmp_99 = tmp2_safe_receiver_6 == null ? null : tmp2_safe_receiver_6.ca();
    var tmp3_safe_receiver_0 = this.xe_1;
    var tmp_100 = tmp3_safe_receiver_0 == null ? null : tmp3_safe_receiver_0.ca();
    var tmp4_safe_receiver_0 = this.af_1;
    var tmp_101 = tmp4_safe_receiver_0 == null ? null : tmp4_safe_receiver_0.ca();
    var tmp5_safe_receiver = this.cf_1;
    var tmp_102 = tmp5_safe_receiver == null ? null : tmp5_safe_receiver.ca();
    var tmp6_safe_receiver = this.ye_1;
    var tmp_103 = listOf_0([tmp_97, tmp_98, this.zf_1, tmp_99, this.ag_1, tmp_100, tmp_101, tmp_102, tmp6_safe_receiver == null ? null : tmp6_safe_receiver.ca(), this.ee_1]);
    // Inline function 'kotlin.collections.map' call
    var this_16 = this.ze_1;
    // Inline function 'kotlin.collections.mapTo' call
    var destination_5 = ArrayList.a1(collectionSizeOrDefault(this_16, 10));
    var _iterator__ex2g4s_11 = this_16.w();
    while (_iterator__ex2g4s_11.x()) {
      var item_3 = _iterator__ex2g4s_11.y();
      var tmp$ret$136 = item_3.ca();
      destination_5.v(tmp$ret$136);
    }
    var tmp_104 = plus(tmp_103, destination_5);
    // Inline function 'kotlin.collections.map' call
    var this_17 = this.ke_1;
    // Inline function 'kotlin.collections.mapTo' call
    var destination_6 = ArrayList.a1(collectionSizeOrDefault(this_17, 10));
    var _iterator__ex2g4s_12 = this_17.w();
    while (_iterator__ex2g4s_12.x()) {
      var item_4 = _iterator__ex2g4s_12.y();
      var tmp$ret$139 = item_4.ca();
      destination_6.v(tmp$ret$139);
    }
    tmp_96.eg_1 = cap(trimEnd(without(this, plus(tmp_104, destination_6)), charArrayOf([_Char___init__impl__6a9atx(44), _Char___init__impl__6a9atx(46), _Char___init__impl__6a9atx(59)])));
    var tmp_105 = this;
    // Inline function 'kotlin.text.ifBlank' call
    var this_18 = this.eg_1;
    var tmp_106;
    if (isBlank(this_18)) {
      tmp_106 = 'Untitled task';
    } else {
      tmp_106 = this_18;
    }
    tmp_105.fg_1 = tmp_106;
    var tmp_107 = this;
    var tmp0_safe_receiver_32 = this.ef_1;
    var tmp_108;
    if (tmp0_safe_receiver_32 == null) {
      tmp_108 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_108 = this.be_1 + this.zd_1.id(tmp0_safe_receiver_32, this.be_1) | 0;
    }
    var tmp1_elvis_lhs_12 = tmp_108;
    var tmp_109;
    if (tmp1_elvis_lhs_12 == null) {
      var tmp2_safe_receiver_7 = this.ge_1;
      tmp_109 = tmp2_safe_receiver_7 == null ? null : tmp2_safe_receiver_7.qd(this.be_1, this.zd_1);
    } else {
      tmp_109 = tmp1_elvis_lhs_12;
    }
    var tmp3_elvis_lhs_2 = tmp_109;
    var tmp_110;
    if (tmp3_elvis_lhs_2 == null) {
      var tmp_111;
      if (this.ff_1 == null) {
        tmp_111 = null;
      } else {
        // Inline function 'kotlin.let' call
        tmp_111 = this.be_1;
      }
      tmp_110 = tmp_111;
    } else {
      tmp_110 = tmp3_elvis_lhs_2;
    }
    tmp_107.gg_1 = tmp_110;
    this.hg_1 = this.of_1 == null ? '' : equals_0(this.of_1, 'me', true) || equals_0(this.of_1, 'io', true) ? 'me' : cap(this.of_1);
  }
  mh() {
    var tmp0 = this.bg_1;
    var tmp = KProperty1;
    // Inline function 'kotlin.getValue' call
    getPropertyCallableRef('marks', 1, tmp, TaskParse$_get_marks_$ref_t3bun0(), null);
    return tmp0.n1();
  }
  oh(word) {
    var tmp0_safe_receiver = this.qe_1;
    var tmp = without(this, listOf_0([this.zf_1, tmp0_safe_receiver == null ? null : tmp0_safe_receiver.ca()]));
    var tmp_0;
    if (word == null) {
      tmp_0 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_0 = joinToString_0(listOfNotNull([word, this.cg_1]), ' ');
    }
    return append(this, tmp, tmp_0);
  }
  ph(t) {
    var tmp0_safe_receiver = this.qe_1;
    var tmp = without(this, listOf_0([this.ag_1, tmp0_safe_receiver == null ? null : tmp0_safe_receiver.ca()]));
    var tmp_0;
    if (t == null) {
      tmp_0 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_0 = 'at ' + t;
    }
    return append(this, tmp, tmp_0);
  }
  qh() {
    var tmp0_safe_receiver = this.qe_1;
    return without(this, listOf_0([this.zf_1, this.ag_1, tmp0_safe_receiver == null ? null : tmp0_safe_receiver.ca()]));
  }
  rh(p) {
    var tmp0_safe_receiver = this.xe_1;
    var tmp = without(this, listOf(tmp0_safe_receiver == null ? null : tmp0_safe_receiver.ca()));
    var tmp_0;
    if (p == null) {
      tmp_0 = null;
    } else {
      // Inline function 'kotlin.takeIf' call
      var tmp_1;
      if (1 <= p ? p <= 3 : false) {
        tmp_1 = p;
      } else {
        tmp_1 = null;
      }
      tmp_0 = tmp_1;
    }
    var tmp2_safe_receiver = tmp_0;
    var tmp_2;
    if (tmp2_safe_receiver == null) {
      tmp_2 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_2 = prioMarks(tmp2_safe_receiver);
    }
    return append(this, tmp, tmp_2);
  }
  sh(d) {
    var tmp = without(this, listOf(this.ee_1));
    var tmp_0;
    if (d == null) {
      tmp_0 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_0 = '~' + durationToken(d);
    }
    return append(this, tmp, tmp_0);
  }
  th(slug) {
    var tmp0_safe_receiver = this.ye_1;
    var tmp = without(this, listOf(tmp0_safe_receiver == null ? null : tmp0_safe_receiver.ca()));
    var tmp_0;
    if (slug == null) {
      tmp_0 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_0 = '&' + slug;
    }
    return append(this, tmp, tmp_0);
  }
  uh() {
    return this.ne_1;
  }
  vh(day, time) {
    var tmp0_safe_receiver = this.me_1;
    return append(this, without(this, listOf(tmp0_safe_receiver == null ? null : tmp0_safe_receiver.ca())), day == null && time == null ? null : joinToString_0(listOfNotNull(['by', day, time]), ' '));
  }
  wh(token) {
    // Inline function 'kotlin.collections.map' call
    var this_0 = this.ke_1;
    // Inline function 'kotlin.collections.mapTo' call
    var destination = ArrayList.a1(collectionSizeOrDefault(this_0, 10));
    var _iterator__ex2g4s = this_0.w();
    while (_iterator__ex2g4s.x()) {
      var item = _iterator__ex2g4s.y();
      var tmp$ret$2 = item.ca();
      destination.v(tmp$ret$2);
    }
    var tmp = without(this, destination);
    var tmp_0;
    if (token == null) {
      tmp_0 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_0 = ';' + token;
    }
    return append(this, tmp, tmp_0);
  }
  xh(phrase) {
    var tmp0_safe_receiver = this.ge_1;
    var tmp = tmp0_safe_receiver == null ? null : tmp0_safe_receiver.od_1;
    var tmp1_safe_receiver = this.dg_1;
    var tmp_0 = without(this, listOf_0([tmp, tmp1_safe_receiver == null ? null : tmp1_safe_receiver.ca()]));
    var tmp_1;
    if (phrase == null) {
      tmp_1 = null;
    } else {
      // Inline function 'kotlin.let' call
      var tmp_2;
      if (this.dg_1 == null) {
        tmp_2 = null;
      } else {
        // Inline function 'kotlin.let' call
        tmp_2 = this.cg_1;
      }
      tmp_1 = joinToString_0(listOfNotNull([phrase, tmp_2]), ' ');
    }
    return append(this, tmp_0, tmp_1);
  }
  yh(tag) {
    var tmp = without(this, emptyList());
    // Inline function 'kotlin.takeIf' call
    var this_0 = '#' + tag;
    var tmp_0;
    var tmp0 = this.ze_1;
    var tmp$ret$2;
    $l$block_0: {
      // Inline function 'kotlin.collections.none' call
      var tmp_1;
      if (isInterface(tmp0, Collection)) {
        tmp_1 = tmp0.e1();
      } else {
        tmp_1 = false;
      }
      if (tmp_1) {
        tmp$ret$2 = true;
        break $l$block_0;
      }
      var _iterator__ex2g4s = tmp0.w();
      while (_iterator__ex2g4s.x()) {
        var element = _iterator__ex2g4s.y();
        if (equals_0(element.bb().b1(1), tag, true)) {
          tmp$ret$2 = false;
          break $l$block_0;
        }
      }
      tmp$ret$2 = true;
    }
    if (tmp$ret$2) {
      tmp_0 = this_0;
    } else {
      tmp_0 = null;
    }
    var tmp$ret$0 = tmp_0;
    return append(this, tmp, tmp$ret$0);
  }
  zh(tag) {
    // Inline function 'kotlin.collections.filter' call
    var tmp0 = this.ze_1;
    // Inline function 'kotlin.collections.filterTo' call
    var destination = ArrayList.u();
    var _iterator__ex2g4s = tmp0.w();
    while (_iterator__ex2g4s.x()) {
      var element = _iterator__ex2g4s.y();
      if (equals_0(element.bb().b1(1), tag, true)) {
        destination.v(element);
      }
    }
    // Inline function 'kotlin.collections.map' call
    // Inline function 'kotlin.collections.mapTo' call
    var destination_0 = ArrayList.a1(collectionSizeOrDefault(destination, 10));
    var _iterator__ex2g4s_0 = destination.w();
    while (_iterator__ex2g4s_0.x()) {
      var item = _iterator__ex2g4s_0.y();
      var tmp$ret$5 = item.ca();
      destination_0.v(tmp$ret$5);
    }
    return without(this, destination_0);
  }
  ai(mention) {
    var tmp0_safe_receiver = this.af_1;
    var tmp = without(this, listOf(tmp0_safe_receiver == null ? null : tmp0_safe_receiver.ca()));
    var tmp_0;
    if (mention == null) {
      tmp_0 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_0 = '@' + mention;
    }
    return append(this, tmp, tmp_0);
  }
  bi(place) {
    var tmp0_safe_receiver = this.cf_1;
    var tmp = without(this, listOf(tmp0_safe_receiver == null ? null : tmp0_safe_receiver.ca()));
    var tmp_0;
    if (place == null) {
      tmp_0 = null;
    } else {
      // Inline function 'kotlin.text.trim' call
      tmp_0 = toString_1(trim(isCharSequence(place) ? place : THROW_CCE()));
    }
    var tmp2_safe_receiver = tmp_0;
    var tmp_1;
    if (tmp2_safe_receiver == null) {
      tmp_1 = null;
    } else {
      // Inline function 'kotlin.text.ifEmpty' call
      var tmp_2;
      // Inline function 'kotlin.text.isEmpty' call
      if (charSequenceLength(tmp2_safe_receiver) === 0) {
        tmp_2 = null;
      } else {
        tmp_2 = tmp2_safe_receiver;
      }
      tmp_1 = tmp_2;
    }
    var tmp3_safe_receiver = tmp_1;
    var tmp_3;
    if (tmp3_safe_receiver == null) {
      tmp_3 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_3 = 'at ' + tmp3_safe_receiver;
    }
    return append(this, tmp, tmp_3);
  }
}
class Companion_10 {
  ci(status) {
    return (200 <= status ? status <= 299 : false) ? AiStatus_Ok_getInstance() : status === 401 || status === 403 ? AiStatus_KeyRejected_getInstance() : status === 402 ? AiStatus_NoCredit_getInstance() : status === 429 ? AiStatus_RateLimited_getInstance() : AiStatus_Failed_getInstance();
  }
}
class AiStatus extends Enum {}
class Reader {
  constructor(text) {
    this.di_1 = text;
    this.ei_1 = 0;
  }
  ii() {
    // Inline function 'kotlin.also' call
    var this_0 = value_0(this, 0);
    peek(this);
    if (this.ei_1 < this.di_1.length) {
      fail(this);
    }
    return this_0;
  }
}
class Json {
  constructor() {
    Json_instance = this;
    this.fi_1 = _Char___init__impl__6a9atx(0);
    this.gi_1 = 64;
    this.hi_1 = Regex.s9('-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?');
  }
  ji(value) {
    // Inline function 'kotlin.text.buildString' call
    // Inline function 'kotlin.apply' call
    var this_0 = StringBuilder.f();
    write(Json_getInstance(), this_0, value);
    return this_0.toString();
  }
  ki(text) {
    return (new Reader(text)).ii();
  }
}
class MistralChat {
  constructor() {
    this.li_1 = 'https://api.mistral.ai/v1';
    this.mi_1 = 'mistral-small-2603';
    this.ni_1 = 'https://api.mistral.ai/v1/models/mistral-small-2603';
    this.oi_1 = 'https://api.mistral.ai/v1/chat/completions';
  }
  pi(key) {
    return to('Authorization', 'Bearer ' + key);
  }
  qi(system, input, maxTokens, json, jpeg) {
    var content = jpeg == null ? input : listOf_0([mapOf_0([to('type', 'image_url'), to('image_url', 'data:image/jpeg;base64,' + jpeg)]), mapOf_0([to('type', 'text'), to('text', input)])]);
    return Json_getInstance().ji(mapOf_0([to('model', 'mistral-small-2603'), to('messages', listOf_0([question$message('system', system), question$message('user', content)])), to('max_tokens', maxTokens), to('temperature', 0), to('reasoning_effort', 'none'), to('response_format', mapOf(to('type', json ? 'json_object' : 'text')))]));
  }
  ri(system, input, maxTokens, json, jpeg, $super) {
    json = json === VOID ? true : json;
    jpeg = jpeg === VOID ? null : jpeg;
    return $super === VOID ? this.qi(system, input, maxTokens, json, jpeg) : $super.qi.call(this, system, input, maxTokens, json, jpeg);
  }
  si(body) {
    var tmp = Json_getInstance().ki(body);
    var tmp0_elvis_lhs = (!(tmp == null) ? isInterface(tmp, KtMap) : false) ? tmp : null;
    var tmp_0;
    if (tmp0_elvis_lhs == null) {
      throw IllegalArgumentException.o('Not an object');
    } else {
      tmp_0 = tmp0_elvis_lhs;
    }
    var root = tmp_0;
    // Inline function 'kotlin.collections.get' call
    var tmp_1 = (isInterface(root, KtMap) ? root : THROW_CCE()).p1('choices');
    var tmp1_safe_receiver = (!(tmp_1 == null) ? isInterface(tmp_1, KtList) : false) ? tmp_1 : null;
    var tmp_2 = tmp1_safe_receiver == null ? null : firstOrNull(tmp1_safe_receiver);
    var tmp2_elvis_lhs = (!(tmp_2 == null) ? isInterface(tmp_2, KtMap) : false) ? tmp_2 : null;
    var tmp_3;
    if (tmp2_elvis_lhs == null) {
      return null;
    } else {
      tmp_3 = tmp2_elvis_lhs;
    }
    var choice = tmp_3;
    var tmp_4;
    // Inline function 'kotlin.collections.contains' call
    // Inline function 'kotlin.collections.containsKey' call
    var key = 'finish_reason';
    if ((isInterface(choice, KtMap) ? choice : THROW_CCE()).o1(key)) {
      // Inline function 'kotlin.collections.get' call
      var key_0 = 'finish_reason';
      var tmp$ret$3 = (isInterface(choice, KtMap) ? choice : THROW_CCE()).p1(key_0);
      tmp_4 = !equals(tmp$ret$3, 'stop');
    } else {
      tmp_4 = false;
    }
    if (tmp_4)
      return null;
    // Inline function 'kotlin.collections.get' call
    var tmp_5 = (isInterface(choice, KtMap) ? choice : THROW_CCE()).p1('message');
    var tmp3_elvis_lhs = (!(tmp_5 == null) ? isInterface(tmp_5, KtMap) : false) ? tmp_5 : null;
    var tmp_6;
    if (tmp3_elvis_lhs == null) {
      return null;
    } else {
      tmp_6 = tmp3_elvis_lhs;
    }
    var message = tmp_6;
    // Inline function 'kotlin.collections.get' call
    var content = (isInterface(message, KtMap) ? message : THROW_CCE()).p1('content');
    var tmp_7;
    if (content == null) {
      tmp_7 = '';
    } else {
      if (typeof content === 'string') {
        tmp_7 = content;
      } else {
        if (isInterface(content, KtList)) {
          // Inline function 'kotlin.collections.filterIsInstance' call
          // Inline function 'kotlin.collections.filterIsInstanceTo' call
          var destination = ArrayList.u();
          var _iterator__ex2g4s = content.w();
          while (_iterator__ex2g4s.x()) {
            var element = _iterator__ex2g4s.y();
            if (!(element == null) ? isInterface(element, KtMap) : false) {
              destination.v(element);
            }
          }
          // Inline function 'kotlin.collections.filter' call
          // Inline function 'kotlin.collections.filterTo' call
          var destination_0 = ArrayList.u();
          var _iterator__ex2g4s_0 = destination.w();
          while (_iterator__ex2g4s_0.x()) {
            var element_0 = _iterator__ex2g4s_0.y();
            // Inline function 'kotlin.collections.get' call
            var tmp$ret$11 = (isInterface(element_0, KtMap) ? element_0 : THROW_CCE()).p1('type');
            if (equals(tmp$ret$11, 'text')) {
              destination_0.v(element_0);
            }
          }
          var tmp_8 = destination_0;
          tmp_7 = joinToString_0(tmp_8, '', VOID, VOID, VOID, VOID, MistralChat$answer$lambda);
        } else {
          tmp_7 = null;
        }
      }
    }
    return tmp_7;
  }
}
class HabitProgress {
  constructor(total, streak, best, lastCompleted, lastScheduled) {
    total = total === VOID ? 0 : total;
    streak = streak === VOID ? 0 : streak;
    best = best === VOID ? 0 : best;
    lastCompleted = lastCompleted === VOID ? null : lastCompleted;
    lastScheduled = lastScheduled === VOID ? null : lastScheduled;
    this.ti_1 = total;
    this.ui_1 = streak;
    this.vi_1 = best;
    this.wi_1 = lastCompleted;
    this.xi_1 = lastScheduled;
  }
  toString() {
    return 'HabitProgress(total=' + this.ti_1 + ', streak=' + this.ui_1 + ', best=' + this.vi_1 + ', lastCompleted=' + this.wi_1 + ', lastScheduled=' + this.xi_1 + ')';
  }
  hashCode() {
    var result = this.ti_1;
    result = imul_0(result, 31) + this.ui_1 | 0;
    result = imul_0(result, 31) + this.vi_1 | 0;
    result = imul_0(result, 31) + (this.wi_1 == null ? 0 : this.wi_1) | 0;
    result = imul_0(result, 31) + (this.xi_1 == null ? 0 : this.xi_1) | 0;
    return result;
  }
  equals(other) {
    if (this === other)
      return true;
    if (!(other instanceof HabitProgress))
      return false;
    if (!(this.ti_1 === other.ti_1))
      return false;
    if (!(this.ui_1 === other.ui_1))
      return false;
    if (!(this.vi_1 === other.vi_1))
      return false;
    if (!(this.wi_1 == other.wi_1))
      return false;
    if (!(this.xi_1 == other.xi_1))
      return false;
    return true;
  }
}
class OccurrencePlan {
  constructor(day, anchorDay, habit, shift) {
    this.yi_1 = day;
    this.zi_1 = anchorDay;
    this.aj_1 = habit;
    this.bj_1 = shift;
  }
  cj(day, recurring, reopen) {
    if (!recurring) {
      reopen(day == null ? null : day + this.bj_1 | 0);
    }
  }
}
class Recurrence {
  constructor(unit, interval, fromCompletion, anchorDay) {
    unit = unit === VOID ? RepeatUnit_Day_getInstance() : unit;
    interval = interval === VOID ? 1 : interval;
    fromCompletion = fromCompletion === VOID ? false : fromCompletion;
    anchorDay = anchorDay === VOID ? null : anchorDay;
    this.rd_1 = unit;
    this.sd_1 = interval;
    this.td_1 = fromCompletion;
    this.ud_1 = anchorDay;
    var containsArg = this.sd_1;
    // Inline function 'kotlin.require' call
    // Inline function 'kotlin.require' call
    if (!(1 <= containsArg ? containsArg <= 999 : false)) {
      var message = 'Failed requirement.';
      throw IllegalArgumentException.o(toString_1(message));
    }
    var tmp;
    if (this.ud_1 == null) {
      tmp = true;
    } else {
      var containsArg_0 = this.ud_1;
      tmp = 1 <= containsArg_0 ? containsArg_0 <= 31 : false;
    }
    // Inline function 'kotlin.require' call
    // Inline function 'kotlin.require' call
    if (!tmp) {
      var message_0 = 'Failed requirement.';
      throw IllegalArgumentException.o(toString_1(message_0));
    }
    // Inline function 'kotlin.require' call
    // Inline function 'kotlin.require' call
    if (!(!this.rd_1.equals(RepeatUnit_Weekday_getInstance()) || this.sd_1 === 1)) {
      var message_1 = 'Failed requirement.';
      throw IllegalArgumentException.o(toString_1(message_1));
    }
  }
  nh() {
    return (this.rd_1.equals(RepeatUnit_Weekday_getInstance()) ? 'Every weekday' : 'Every ' + (this.sd_1 === 1 ? '' : '' + this.sd_1 + ' ') + this.rd_1.fj_1 + (this.sd_1 === 1 ? '' : 's')) + (this.td_1 ? ' after completion' : '');
  }
  vd(today) {
    var tmp;
    if (this.rd_1.equals(RepeatUnit_Weekday_getInstance())) {
      switch (dayOfWeek(today)) {
        case 6:
          tmp = today + 2 | 0;
          break;
        case 7:
          tmp = today + 1 | 0;
          break;
        default:
          tmp = today;
          break;
      }
    } else {
      tmp = today;
    }
    return tmp;
  }
  gj(scheduled, completed, calendar) {
    var base = this.td_1 ? completed : scheduled;
    var tmp;
    switch (this.rd_1.s1_1) {
      case 4:
        // Inline function 'kotlin.comparisons.maxOf' call

        var tmp$ret$0 = Math.max(scheduled, completed);
        tmp = this.vd(tmp$ret$0 + 1 | 0);
        break;
      case 0:
      case 1:
        var step = this.rd_1.equals(RepeatUnit_Day_getInstance()) ? this.sd_1 : imul_0(this.sd_1, 7);
        // Inline function 'kotlin.comparisons.maxOf' call

        var b = completed - base | 0;
        var tmp$ret$1 = Math.max(0, b);
        tmp = base + imul_0((tmp$ret$1 / step | 0) + 1 | 0, step) | 0;
        break;
      case 2:
      case 3:
        var step_0 = this.rd_1.equals(RepeatUnit_Month_getInstance()) ? this.sd_1 : imul_0(this.sd_1, 12);
        var tmp_0;
        if (this.td_1) {
          tmp_0 = calendar.ij_1(completed);
        } else {
          var tmp1_elvis_lhs = this.ud_1;
          tmp_0 = tmp1_elvis_lhs == null ? calendar.ij_1(base) : tmp1_elvis_lhs;
        }

        var anchor = tmp_0;
        var start = calendar.hj_1(base);
        var elapsed = calendar.hj_1(completed) - start | 0;
        // Inline function 'kotlin.comparisons.maxOf' call

        var b_0 = elapsed / step_0 | 0;
        var tmp$ret$2 = Math.max(1, b_0);
        var target = start + imul_0(tmp$ret$2, step_0) | 0;
        var candidate = calendar.jj_1(target, anchor);
        tmp = candidate > completed ? candidate : calendar.jj_1(target + step_0 | 0, anchor);
        break;
      default:
        noWhenBranchMatchedException();
        break;
    }
    return tmp;
  }
  kj(scheduled, today, previous, calendar) {
    var anchored = this.ud_1 == null ? this.lj(VOID, VOID, VOID, calendar.ij_1(scheduled)) : this;
    var day = anchored.gj(scheduled, today, calendar);
    var consecutive = today <= scheduled && !(previous.xi_1 == null) && !(previous.wi_1 == null) && anchored.gj(previous.xi_1, previous.wi_1, calendar) === scheduled;
    var streak = consecutive ? incrementCount(previous.ui_1) : 1;
    var tmp = incrementCount(previous.ti_1);
    // Inline function 'kotlin.comparisons.maxOf' call
    var a = previous.vi_1;
    var tmp$ret$0 = Math.max(a, streak);
    var habit = new HabitProgress(tmp, streak, tmp$ret$0, today, scheduled);
    return new OccurrencePlan(day, ensureNotNull(anchored.ud_1), habit, day - scheduled | 0);
  }
  mj(unit, interval, fromCompletion, anchorDay) {
    return new Recurrence(unit, interval, fromCompletion, anchorDay);
  }
  lj(unit, interval, fromCompletion, anchorDay, $super) {
    unit = unit === VOID ? this.rd_1 : unit;
    interval = interval === VOID ? this.sd_1 : interval;
    fromCompletion = fromCompletion === VOID ? this.td_1 : fromCompletion;
    anchorDay = anchorDay === VOID ? this.ud_1 : anchorDay;
    return $super === VOID ? this.mj(unit, interval, fromCompletion, anchorDay) : $super.mj.call(this, unit, interval, fromCompletion, anchorDay);
  }
  toString() {
    return 'Recurrence(unit=' + this.rd_1.toString() + ', interval=' + this.sd_1 + ', fromCompletion=' + this.td_1 + ', anchorDay=' + this.ud_1 + ')';
  }
  hashCode() {
    var result = this.rd_1.hashCode();
    result = imul_0(result, 31) + this.sd_1 | 0;
    result = imul_0(result, 31) + getBooleanHashCode(this.td_1) | 0;
    result = imul_0(result, 31) + (this.ud_1 == null ? 0 : this.ud_1) | 0;
    return result;
  }
  equals(other) {
    if (this === other)
      return true;
    if (!(other instanceof Recurrence))
      return false;
    if (!this.rd_1.equals(other.rd_1))
      return false;
    if (!(this.sd_1 === other.sd_1))
      return false;
    if (!(this.td_1 === other.td_1))
      return false;
    if (!(this.ud_1 == other.ud_1))
      return false;
    return true;
  }
}
class RecurrenceCalendar {
  constructor(monthIndex, dayOfMonth, inMonth) {
    this.hj_1 = monthIndex;
    this.ij_1 = dayOfMonth;
    this.jj_1 = inMonth;
  }
}
class RepeatUnit extends Enum {
  constructor(name, ordinal, label) {
    super(name, ordinal);
    this.fj_1 = label;
  }
}
class ReminderSchedule {
  constructor() {
    ReminderSchedule_instance = this;
    this.nj_1 = Regex.r9('(\\d{1,2}):(\\d{2})\\s*(AM|PM)', RegexOption_IGNORE_CASE_getInstance());
  }
  oj(label) {
    // Inline function 'kotlin.text.isEmpty' call
    if (charSequenceLength(label) === 0)
      return null;
    // Inline function 'kotlin.text.trim' call
    var tmp$ret$1 = toString_1(trim(isCharSequence(label) ? label : THROW_CCE()));
    var tmp0_elvis_lhs = this.nj_1.y9(tmp$ret$1);
    var tmp;
    if (tmp0_elvis_lhs == null) {
      return null;
    } else {
      tmp = tmp0_elvis_lhs;
    }
    var match = tmp;
    var minutes = toInt(match.bb().b1(2));
    if (minutes > 59)
      return null;
    var hour = (toInt(match.bb().b1(1)) % 12 | 0) + (equals_0(match.bb().b1(3), 'PM', true) ? 12 : 0) | 0;
    return imul_0(hour, 60) + minutes | 0;
  }
  pj(who) {
    var tmp;
    // Inline function 'kotlin.text.isEmpty' call
    if (charSequenceLength(who) === 0) {
      tmp = true;
    } else {
      tmp = who === 'me';
    }
    return tmp;
  }
  qj(day, time) {
    var tmp;
    if (day == null) {
      tmp = null;
    } else {
      // Inline function 'kotlin.let' call
      var tmp_0 = day * 1440.0;
      var tmp0_elvis_lhs = ReminderSchedule_getInstance().oj(time);
      tmp = tmp_0 + (tmp0_elvis_lhs == null ? get_MORNING() : tmp0_elvis_lhs);
    }
    return tmp;
  }
  rj(reminder, moment) {
    var tmp;
    if (reminder instanceof At) {
      tmp = reminder.xd_1;
    } else {
      if (reminder instanceof Before) {
        tmp = moment == null ? null : moment - reminder.wd_1;
      } else {
        noWhenBranchMatchedException();
      }
    }
    return tmp;
  }
  sj(day, time, who, done, reminders, lead) {
    if (done || !this.pj(who))
      return emptyList();
    var tmp;
    if (!(lead == null) && !(day == null)) {
      // Inline function 'kotlin.text.isNotEmpty' call
      tmp = charSequenceLength(time) > 0;
    } else {
      tmp = false;
    }
    var automatic = tmp;
    if (reminders.e1() && !automatic)
      return emptyList();
    var moment = this.qj(day, time);
    // Inline function 'kotlin.collections.mutableSetOf' call
    var times = LinkedHashSet.f1();
    var _iterator__ex2g4s = reminders.w();
    while (_iterator__ex2g4s.x()) {
      var r = _iterator__ex2g4s.y();
      var tmp0_safe_receiver = this.rj(r, moment);
      if (tmp0_safe_receiver == null)
        null;
      else {
        // Inline function 'kotlin.let' call
        times.v(tmp0_safe_receiver);
      }
    }
    if (automatic && !(moment == null) && !(lead == null)) {
      times.v(moment - lead);
    }
    return sorted(times);
  }
  tj(day, time, now, afterMinuteStart) {
    if (day == null)
      return false;
    var start = day * 1440.0;
    var tmp0_elvis_lhs = this.oj(time);
    var tmp;
    if (tmp0_elvis_lhs == null) {
      return now >= start + 1440;
    } else {
      tmp = tmp0_elvis_lhs;
    }
    var minute = tmp;
    var end = start + minute;
    return now > end || (afterMinuteStart && now === end);
  }
  uj(day, time, now, afterMinuteStart, $super) {
    afterMinuteStart = afterMinuteStart === VOID ? false : afterMinuteStart;
    return $super === VOID ? this.tj(day, time, now, afterMinuteStart) : $super.tj.call(this, day, time, now, afterMinuteStart);
  }
}
class Reading {
  constructor(title, day, time, deadline, deadlineTime, priority, location, space, project) {
    day = day === VOID ? null : day;
    time = time === VOID ? null : time;
    deadline = deadline === VOID ? null : deadline;
    deadlineTime = deadlineTime === VOID ? null : deadlineTime;
    priority = priority === VOID ? null : priority;
    location = location === VOID ? null : location;
    space = space === VOID ? null : space;
    project = project === VOID ? null : project;
    this.vj_1 = title;
    this.wj_1 = day;
    this.xj_1 = time;
    this.yj_1 = deadline;
    this.zj_1 = deadlineTime;
    this.ak_1 = priority;
    this.bk_1 = location;
    this.ck_1 = space;
    this.dk_1 = project;
  }
  toString() {
    return 'Reading(title=' + this.vj_1 + ', day=' + this.wj_1 + ', time=' + this.xj_1 + ', deadline=' + this.yj_1 + ', deadlineTime=' + this.zj_1 + ', priority=' + this.ak_1 + ', location=' + this.bk_1 + ', space=' + this.ck_1 + ', project=' + this.dk_1 + ')';
  }
  hashCode() {
    var result = getStringHashCode(this.vj_1);
    result = imul_0(result, 31) + (this.wj_1 == null ? 0 : this.wj_1) | 0;
    result = imul_0(result, 31) + (this.xj_1 == null ? 0 : this.xj_1) | 0;
    result = imul_0(result, 31) + (this.yj_1 == null ? 0 : this.yj_1) | 0;
    result = imul_0(result, 31) + (this.zj_1 == null ? 0 : this.zj_1) | 0;
    result = imul_0(result, 31) + (this.ak_1 == null ? 0 : this.ak_1) | 0;
    result = imul_0(result, 31) + (this.bk_1 == null ? 0 : getStringHashCode(this.bk_1)) | 0;
    result = imul_0(result, 31) + (this.ck_1 == null ? 0 : getStringHashCode(this.ck_1)) | 0;
    result = imul_0(result, 31) + (this.dk_1 == null ? 0 : getStringHashCode(this.dk_1)) | 0;
    return result;
  }
  equals(other) {
    if (this === other)
      return true;
    if (!(other instanceof Reading))
      return false;
    if (!(this.vj_1 === other.vj_1))
      return false;
    if (!(this.wj_1 == other.wj_1))
      return false;
    if (!(this.xj_1 == other.xj_1))
      return false;
    if (!(this.yj_1 == other.yj_1))
      return false;
    if (!(this.zj_1 == other.zj_1))
      return false;
    if (!(this.ak_1 == other.ak_1))
      return false;
    if (!(this.bk_1 == other.bk_1))
      return false;
    if (!(this.ck_1 == other.ck_1))
      return false;
    if (!(this.dk_1 == other.dk_1))
      return false;
    return true;
  }
}
class TaskField extends Enum {}
class TidyReview {
  constructor(rules, ai, spaceKnown, sameSpaceName, sameProjectName) {
    this.ek_1 = ai;
    this.fk_1 = !(this.ek_1.vj_1 === rules.vj_1);
    var tmp = this;
    // Inline function 'kotlin.collections.buildList' call
    // Inline function 'kotlin.collections.buildListInternal' call
    // Inline function 'kotlin.apply' call
    var this_0 = ArrayList.u();
    if (!(rules.wj_1 == this.ek_1.wj_1)) {
      this_0.v(TaskField_Day_getInstance());
    }
    if (!(rules.xj_1 == this.ek_1.xj_1)) {
      this_0.v(TaskField_Time_getInstance());
    }
    if (!(rules.yj_1 == this.ek_1.yj_1)) {
      this_0.v(TaskField_Deadline_getInstance());
    }
    if (!(rules.zj_1 == this.ek_1.zj_1)) {
      this_0.v(TaskField_DeadlineTime_getInstance());
    }
    if (!(rules.ak_1 == this.ek_1.ak_1)) {
      this_0.v(TaskField_Priority_getInstance());
    }
    if (!(place(rules.bk_1) == place(this.ek_1.bk_1))) {
      this_0.v(TaskField_Location_getInstance());
    }
    if (spaceKnown && !same(this, rules.ck_1, this.ek_1.ck_1, sameSpaceName)) {
      this_0.v(TaskField_Space_getInstance());
    }
    if (!same(this, rules.dk_1, this.ek_1.dk_1, sameProjectName) || (this_0.j1(TaskField_Space_getInstance()) && (!(rules.dk_1 == null) || !(this.ek_1.dk_1 == null)))) {
      this_0.v(TaskField_Project_getInstance());
    }
    tmp.gk_1 = this_0.h4();
  }
  hk(aiWins) {
    return this.gk_1.e1() ? this.fk_1 : aiWins;
  }
  ik(aiWins) {
    return aiWins && (this.gk_1.j1(TaskField_Space_getInstance()) || this.gk_1.j1(TaskField_Project_getInstance()));
  }
}
class AddReading {
  constructor(text, places, now, morning, afternoon, evening, yearOf, dateOf, dateLabel, weekdayName) {
    this.jk_1 = new TaskParse(text, asList(places), now, new AddCalendar(yearOf, dateOf, dateLabel, weekdayName), new DayParts(morning, afternoon, evening));
    this.title = this.jk_1.fg_1;
    this.dateWord = this.jk_1.ef_1;
    this.dateSet = this.jk_1.df_1;
    this.dateVal = this.jk_1.hf_1;
    this.day = this.jk_1.gg_1;
    this.time = this.jk_1.ff_1;
    var tmp = this;
    var tmp0_safe_receiver = this.jk_1.ff_1;
    var tmp_0;
    if (tmp0_safe_receiver == null) {
      tmp_0 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_0 = formatTime(tmp0_safe_receiver);
    }
    var tmp1_elvis_lhs = tmp_0;
    tmp.taskTime = tmp1_elvis_lhs == null ? '' : tmp1_elvis_lhs;
    this.deadlineWord = this.jk_1.rf_1;
    this.deadlineSet = this.jk_1.qf_1;
    this.deadlineAt = this.jk_1.uh();
    this.deadlineVal = this.jk_1.tf_1;
    this.deadline = this.jk_1.uf_1;
    var tmp_1 = this;
    var tmp0_safe_receiver_0 = this.jk_1.uh();
    var tmp_2;
    if (tmp0_safe_receiver_0 == null) {
      tmp_2 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_2 = formatTime(tmp0_safe_receiver_0);
    }
    var tmp1_elvis_lhs_0 = tmp_2;
    tmp_1.deadlineTime = tmp1_elvis_lhs_0 == null ? '' : tmp1_elvis_lhs_0;
    this.durationMinutes = this.jk_1.de_1;
    this.prio = this.jk_1.if_1;
    this.prioVal = this.jk_1.jf_1;
    this.projectToken = this.jk_1.kf_1;
    var tmp_3 = this;
    // Inline function 'kotlin.collections.toTypedArray' call
    var this_0 = this.jk_1.lf_1;
    tmp_3.tags = copyToArray(this_0);
    var tmp_4 = this;
    // Inline function 'kotlin.collections.toTypedArray' call
    var this_1 = this.jk_1.mf_1;
    tmp_4.tagsWritten = copyToArray(this_1);
    this.tagVal = this.jk_1.nf_1;
    this.who = this.jk_1.of_1;
    this.whoVal = this.jk_1.pf_1;
    this.assignedTo = this.jk_1.hg_1;
    this.location = this.jk_1.wf_1;
    this.locVal = this.jk_1.xf_1;
    var tmp_5 = this;
    // Inline function 'kotlin.collections.toTypedArray' call
    var this_2 = this.jk_1.yf_1;
    tmp_5.chips = copyToArray(this_2);
    var tmp_6 = this;
    var tmp0_safe_receiver_1 = this.jk_1.he_1;
    var tmp1_safe_receiver = tmp0_safe_receiver_1 == null ? null : tmp0_safe_receiver_1.rd_1;
    tmp_6.unit = tmp1_safe_receiver == null ? null : tmp1_safe_receiver.r1_1;
    var tmp_7 = this;
    var tmp0_safe_receiver_2 = this.jk_1.he_1;
    var tmp1_elvis_lhs_1 = tmp0_safe_receiver_2 == null ? null : tmp0_safe_receiver_2.sd_1;
    tmp_7.interval = tmp1_elvis_lhs_1 == null ? 1 : tmp1_elvis_lhs_1;
    var tmp_8 = this;
    var tmp0_safe_receiver_3 = this.jk_1.he_1;
    var tmp1_elvis_lhs_2 = tmp0_safe_receiver_3 == null ? null : tmp0_safe_receiver_3.td_1;
    tmp_8.fromCompletion = tmp1_elvis_lhs_2 == null ? false : tmp1_elvis_lhs_2;
    var tmp_9 = this;
    // Inline function 'kotlin.collections.map' call
    var this_3 = this.jk_1.vf_1;
    // Inline function 'kotlin.collections.mapTo' call
    var destination = ArrayList.a1(collectionSizeOrDefault(this_3, 10));
    var _iterator__ex2g4s = this_3.w();
    while (_iterator__ex2g4s.x()) {
      var item = _iterator__ex2g4s.y();
      var tmp_10;
      if (item instanceof Before) {
        tmp_10 = new Alarm(true, item.wd_1);
      } else {
        if (item instanceof At) {
          tmp_10 = new Alarm(false, item.xd_1);
        } else {
          noWhenBranchMatchedException();
        }
      }
      var tmp$ret$9 = tmp_10;
      destination.v(tmp$ret$9);
    }
    // Inline function 'kotlin.collections.toTypedArray' call
    tmp_9.reminders = copyToArray(destination);
    var tmp_11 = this;
    // Inline function 'kotlin.collections.map' call
    var this_4 = this.jk_1.mh();
    // Inline function 'kotlin.collections.mapTo' call
    var destination_0 = ArrayList.a1(collectionSizeOrDefault(this_4, 10));
    var _iterator__ex2g4s_0 = this_4.w();
    while (_iterator__ex2g4s_0.x()) {
      var item_0 = _iterator__ex2g4s_0.y();
      var mark = item_0.qb();
      var range = item_0.rb();
      var tmp$ret$13 = new Mark(mark.r1_1, range.qc_1, range.rc_1 + 1 | 0);
      destination_0.v(tmp$ret$13);
    }
    // Inline function 'kotlin.collections.toTypedArray' call
    tmp_11.marks = copyToArray(destination_0);
  }
  kk() {
    return this.title;
  }
  lk() {
    return this.dateWord;
  }
  mk() {
    return this.dateSet;
  }
  nk() {
    return this.dateVal;
  }
  ok() {
    return this.day;
  }
  pk() {
    return this.time;
  }
  qk() {
    return this.taskTime;
  }
  rk() {
    return this.deadlineWord;
  }
  sk() {
    return this.deadlineSet;
  }
  uh() {
    return this.deadlineAt;
  }
  tk() {
    return this.deadlineVal;
  }
  uk() {
    return this.deadline;
  }
  vk() {
    return this.deadlineTime;
  }
  wk() {
    return this.durationMinutes;
  }
  xk() {
    return this.prio;
  }
  yk() {
    return this.prioVal;
  }
  zk() {
    return this.projectToken;
  }
  al() {
    return this.tags;
  }
  bl() {
    return this.tagsWritten;
  }
  cl() {
    return this.tagVal;
  }
  dl() {
    return this.who;
  }
  el() {
    return this.whoVal;
  }
  fl() {
    return this.assignedTo;
  }
  gl() {
    return this.location;
  }
  hl() {
    return this.locVal;
  }
  il() {
    return this.chips;
  }
  jl() {
    return this.unit;
  }
  kl() {
    return this.interval;
  }
  ll() {
    return this.fromCompletion;
  }
  ml() {
    return this.reminders;
  }
  mh() {
    return this.marks;
  }
  withDate(word) {
    return this.jk_1.oh(word);
  }
  withTime(time) {
    return this.jk_1.ph(time);
  }
  withoutDate() {
    return this.jk_1.qh();
  }
  withPrio(priority) {
    return this.jk_1.rh(priority);
  }
  withDuration(minutes) {
    return this.jk_1.sh(minutes);
  }
  withProject(slug) {
    return this.jk_1.th(slug);
  }
  withDeadline(day, time) {
    return this.jk_1.vh(day, time);
  }
  withReminder(token) {
    return this.jk_1.wh(token);
  }
  withRepeat(phrase) {
    return this.jk_1.xh(phrase);
  }
  withTag(tag) {
    return this.jk_1.yh(tag);
  }
  withoutTag(tag) {
    return this.jk_1.zh(tag);
  }
  withPerson(mention) {
    return this.jk_1.ai(mention);
  }
  withPlace(place) {
    return this.jk_1.bi(place);
  }
}
class Alarm {
  constructor(before, minutes) {
    this.before = before;
    this.minutes = minutes;
  }
  nl() {
    return this.before;
  }
  ol() {
    return this.minutes;
  }
}
class CompletedOccurrence {
  constructor(plan) {
    this.pl_1 = plan;
    this.day = this.pl_1.yi_1;
    this.anchorDay = this.pl_1.zi_1;
    this.total = this.pl_1.aj_1.ti_1;
    this.streak = this.pl_1.aj_1.ui_1;
    this.best = this.pl_1.aj_1.vi_1;
    this.lastCompleted = ensureNotNull(this.pl_1.aj_1.wi_1);
    this.lastScheduled = ensureNotNull(this.pl_1.aj_1.xi_1);
  }
  ok() {
    return this.day;
  }
  ql() {
    return this.anchorDay;
  }
  rl() {
    return this.total;
  }
  sl() {
    return this.streak;
  }
  tl() {
    return this.best;
  }
  ul() {
    return this.lastCompleted;
  }
  vl() {
    return this.lastScheduled;
  }
  resetChild(day, recurring, reopen) {
    return this.pl_1.cj(day, recurring, reopen);
  }
}
class Mark {
  constructor(mark, start, end) {
    this.mark = mark;
    this.start = start;
    this.end = end;
  }
  wl() {
    return this.mark;
  }
  ga() {
    return this.start;
  }
  xl() {
    return this.end;
  }
}
class MistralAi {
  constructor() {
    this.keyCheck = 'https://api.mistral.ai/v1/models/mistral-small-2603';
    this.questions = 'https://api.mistral.ai/v1/chat/completions';
  }
  yl() {
    return this.keyCheck;
  }
  zl() {
    return this.questions;
  }
  authorization(key) {
    // Inline function 'kotlin.let' call
    var destruct = MistralChat_instance.pi(key);
    var name = destruct.qb();
    var value = destruct.rb();
    // Inline function 'kotlin.arrayOf' call
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    return [name, value];
  }
  question(system, input, maxTokens) {
    return MistralChat_instance.ri(system, input, maxTokens);
  }
  read(status, body) {
    var meaning = Companion_instance_10.ci(status);
    if (!meaning.equals(AiStatus_Ok_getInstance()))
      return new MistralAnswer(meaning.r1_1, null);
    var tmp;
    try {
      tmp = new MistralAnswer(meaning.r1_1, MistralChat_instance.si(body));
    } catch ($p) {
      var tmp_0;
      if ($p instanceof IllegalArgumentException) {
        var _unused_var__etf5q3 = $p;
        tmp_0 = new MistralAnswer('Failed', null);
      } else {
        throw $p;
      }
      tmp = tmp_0;
    }
    return tmp;
  }
}
class MistralAnswer {
  constructor(status, text) {
    this.status = status;
    this.text = text;
  }
  am() {
    return this.status;
  }
  bm() {
    return this.text;
  }
}
class RepeatSchedule {
  constructor(monthIndex, dayOfMonth, inMonth) {
    this.cm_1 = new RecurrenceCalendar(monthIndex, dayOfMonth, inMonth);
  }
  next(unit, interval, fromCompletion, anchorDay, scheduled, completed) {
    return (new Recurrence(valueOf(unit), interval, fromCompletion, anchorDay)).gj(scheduled, completed, this.cm_1);
  }
  complete(unit, interval, fromCompletion, anchorDay, scheduled, today, total, streak, best, lastCompleted, lastScheduled) {
    var previous = new HabitProgress(total, streak, best, lastCompleted, lastScheduled);
    var rule = new Recurrence(valueOf(unit), interval, fromCompletion, anchorDay);
    return new CompletedOccurrence(rule.kj(scheduled, today, previous, this.cm_1));
  }
  currentStreak(streak, day, done, today) {
    return visibleStreak(streak, day, done, today);
  }
}
class TaskReminders {
  times(day, time, who, done, at, before, lead) {
    // Inline function 'kotlin.collections.buildList' call
    // Inline function 'kotlin.collections.buildListInternal' call
    // Inline function 'kotlin.apply' call
    var this_0 = ArrayList.u();
    var inductionVariable = 0;
    var last = at.length;
    while (inductionVariable < last) {
      var minute = at[inductionVariable];
      inductionVariable = inductionVariable + 1 | 0;
      this_0.v(new At(minute));
    }
    var inductionVariable_0 = 0;
    var last_0 = before.length;
    while (inductionVariable_0 < last_0) {
      var minutes = before[inductionVariable_0];
      inductionVariable_0 = inductionVariable_0 + 1 | 0;
      this_0.v(new Before(minutes));
    }
    var reminders = this_0.h4();
    // Inline function 'kotlin.collections.toTypedArray' call
    var this_1 = ReminderSchedule_getInstance().sj(day, time, who, done, reminders, lead);
    return copyToArray(this_1);
  }
  deadlinePassed(day, time, now) {
    return ReminderSchedule_getInstance().uj(day, time, now);
  }
}
class TidyReading {
  constructor(title, day, time, deadline, deadlineTime, priority, location, space, project) {
    this.dm_1 = new Reading(title, day, time, deadline, deadlineTime, priority, location, space, project);
  }
  em() {
    return this.dm_1;
  }
}
class TidyDecision {
  constructor(rules, ai, spaceKnown, sameSpaceName, sameProjectName) {
    this.fm_1 = new TidyReview(rules.dm_1, ai.dm_1, spaceKnown, sameSpaceName, sameProjectName);
    var tmp = this;
    // Inline function 'kotlin.collections.map' call
    var this_0 = this.fm_1.gk_1;
    // Inline function 'kotlin.collections.mapTo' call
    var destination = ArrayList.a1(collectionSizeOrDefault(this_0, 10));
    var _iterator__ex2g4s = this_0.w();
    while (_iterator__ex2g4s.x()) {
      var item = _iterator__ex2g4s.y();
      var tmp$ret$2 = item.r1_1;
      destination.v(tmp$ret$2);
    }
    // Inline function 'kotlin.collections.toTypedArray' call
    tmp.disagreements = copyToArray(destination);
    this.retitled = this.fm_1.fk_1;
  }
  gm() {
    return this.disagreements;
  }
  hm() {
    return this.retitled;
  }
  changes(aiWins) {
    return this.fm_1.hk(aiWins);
  }
  movesProject(aiWins) {
    return this.fm_1.ik(aiWins);
  }
  textOnAdd(written, places, now, morning, afternoon, evening, yearOf, dateOf, dateLabel, weekdayName, dateWordFor, projectKey) {
    return textOnAdd(this.fm_1, written, asList(places), now, new DayParts(morning, afternoon, evening), new AddCalendar(yearOf, dateOf, dateLabel, weekdayName), dateWordFor, projectKey);
  }
}
//endregion
function indexOf(_this__u8e3s4, element) {
  if (element == null) {
    var inductionVariable = 0;
    var last = _this__u8e3s4.length - 1 | 0;
    if (inductionVariable <= last)
      do {
        var index = inductionVariable;
        inductionVariable = inductionVariable + 1 | 0;
        if (_this__u8e3s4[index] == null) {
          return index;
        }
      }
       while (inductionVariable <= last);
  } else {
    var inductionVariable_0 = 0;
    var last_0 = _this__u8e3s4.length - 1 | 0;
    if (inductionVariable_0 <= last_0)
      do {
        var index_0 = inductionVariable_0;
        inductionVariable_0 = inductionVariable_0 + 1 | 0;
        if (equals(element, _this__u8e3s4[index_0])) {
          return index_0;
        }
      }
       while (inductionVariable_0 <= last_0);
  }
  return -1;
}
function get_lastIndex(_this__u8e3s4) {
  return _this__u8e3s4.length - 1 | 0;
}
function joinToString(_this__u8e3s4, separator, prefix, postfix, limit, truncated, transform) {
  separator = separator === VOID ? ', ' : separator;
  prefix = prefix === VOID ? '' : prefix;
  postfix = postfix === VOID ? '' : postfix;
  limit = limit === VOID ? -1 : limit;
  truncated = truncated === VOID ? '...' : truncated;
  transform = transform === VOID ? null : transform;
  return joinTo(_this__u8e3s4, StringBuilder.f(), separator, prefix, postfix, limit, truncated, transform).toString();
}
function joinTo(_this__u8e3s4, buffer, separator, prefix, postfix, limit, truncated, transform) {
  separator = separator === VOID ? ', ' : separator;
  prefix = prefix === VOID ? '' : prefix;
  postfix = postfix === VOID ? '' : postfix;
  limit = limit === VOID ? -1 : limit;
  truncated = truncated === VOID ? '...' : truncated;
  transform = transform === VOID ? null : transform;
  buffer.g(prefix);
  var count = 0;
  var inductionVariable = 0;
  var last = _this__u8e3s4.length;
  $l$loop: while (inductionVariable < last) {
    var element = _this__u8e3s4[inductionVariable];
    inductionVariable = inductionVariable + 1 | 0;
    count = count + 1 | 0;
    if (count > 1) {
      buffer.g(separator);
    }
    if (limit < 0 || count <= limit) {
      appendElement(buffer, element, transform);
    } else
      break $l$loop;
  }
  if (limit >= 0 && count > limit) {
    buffer.g(truncated);
  }
  buffer.g(postfix);
  return buffer;
}
function contains(_this__u8e3s4, element) {
  return indexOf_0(_this__u8e3s4, element) >= 0;
}
function single(_this__u8e3s4) {
  var tmp;
  switch (_this__u8e3s4.length) {
    case 0:
      throw NoSuchElementException.k('Array is empty.');
    case 1:
      tmp = _this__u8e3s4[0];
      break;
    default:
      throw IllegalArgumentException.o('Array has more than one element.');
  }
  return tmp;
}
function toSet(_this__u8e3s4) {
  switch (_this__u8e3s4.length) {
    case 0:
      return emptySet();
    case 1:
      return setOf(_this__u8e3s4[0]);
    default:
      return toCollection(_this__u8e3s4, LinkedHashSet.q(mapCapacity(_this__u8e3s4.length)));
  }
}
function filterNotNull(_this__u8e3s4) {
  return filterNotNullTo(_this__u8e3s4, ArrayList.u());
}
function indexOf_0(_this__u8e3s4, element) {
  var inductionVariable = 0;
  var last = _this__u8e3s4.length - 1 | 0;
  if (inductionVariable <= last)
    do {
      var index = inductionVariable;
      inductionVariable = inductionVariable + 1 | 0;
      if (element === _this__u8e3s4[index]) {
        return index;
      }
    }
     while (inductionVariable <= last);
  return -1;
}
function toCollection(_this__u8e3s4, destination) {
  var inductionVariable = 0;
  var last = _this__u8e3s4.length;
  while (inductionVariable < last) {
    var item = _this__u8e3s4[inductionVariable];
    inductionVariable = inductionVariable + 1 | 0;
    destination.v(item);
  }
  return destination;
}
function filterNotNullTo(_this__u8e3s4, destination) {
  var inductionVariable = 0;
  var last = _this__u8e3s4.length;
  while (inductionVariable < last) {
    var element = _this__u8e3s4[inductionVariable];
    inductionVariable = inductionVariable + 1 | 0;
    if (!(element == null)) {
      destination.v(element);
    }
  }
  return destination;
}
function joinToString_0(_this__u8e3s4, separator, prefix, postfix, limit, truncated, transform) {
  separator = separator === VOID ? ', ' : separator;
  prefix = prefix === VOID ? '' : prefix;
  postfix = postfix === VOID ? '' : postfix;
  limit = limit === VOID ? -1 : limit;
  truncated = truncated === VOID ? '...' : truncated;
  transform = transform === VOID ? null : transform;
  return joinTo_0(_this__u8e3s4, StringBuilder.f(), separator, prefix, postfix, limit, truncated, transform).toString();
}
function joinTo_0(_this__u8e3s4, buffer, separator, prefix, postfix, limit, truncated, transform) {
  separator = separator === VOID ? ', ' : separator;
  prefix = prefix === VOID ? '' : prefix;
  postfix = postfix === VOID ? '' : postfix;
  limit = limit === VOID ? -1 : limit;
  truncated = truncated === VOID ? '...' : truncated;
  transform = transform === VOID ? null : transform;
  buffer.g(prefix);
  var count = 0;
  var _iterator__ex2g4s = _this__u8e3s4.w();
  $l$loop: while (_iterator__ex2g4s.x()) {
    var element = _iterator__ex2g4s.y();
    count = count + 1 | 0;
    if (count > 1) {
      buffer.g(separator);
    }
    if (limit < 0 || count <= limit) {
      appendElement(buffer, element, transform);
    } else
      break $l$loop;
  }
  if (limit >= 0 && count > limit) {
    buffer.g(truncated);
  }
  buffer.g(postfix);
  return buffer;
}
function take(_this__u8e3s4, n) {
  // Inline function 'kotlin.require' call
  if (!(n >= 0)) {
    var message = 'Requested element count ' + n + ' is less than zero.';
    throw IllegalArgumentException.o(toString_1(message));
  }
  if (n === 0)
    return emptyList();
  if (isInterface(_this__u8e3s4, Collection)) {
    if (n >= _this__u8e3s4.z())
      return toList(_this__u8e3s4);
    if (n === 1)
      return listOf(first_0(_this__u8e3s4));
  }
  var count = 0;
  var list = ArrayList.a1(n);
  var _iterator__ex2g4s = _this__u8e3s4.w();
  $l$loop: while (_iterator__ex2g4s.x()) {
    var item = _iterator__ex2g4s.y();
    list.v(item);
    count = count + 1 | 0;
    if (count === n)
      break $l$loop;
  }
  return optimizeReadOnlyList(list);
}
function count(_this__u8e3s4) {
  if (isInterface(_this__u8e3s4, Collection))
    return _this__u8e3s4.z();
  var count = 0;
  var _iterator__ex2g4s = _this__u8e3s4.w();
  while (_iterator__ex2g4s.x()) {
    var element = _iterator__ex2g4s.y();
    count = count + 1 | 0;
    checkCountOverflow(count);
  }
  return count;
}
function getOrNull(_this__u8e3s4, index) {
  return (0 <= index ? index < _this__u8e3s4.z() : false) ? _this__u8e3s4.b1(index) : null;
}
function filterNotNull_0(_this__u8e3s4) {
  return filterNotNullTo_0(_this__u8e3s4, ArrayList.u());
}
function plus(_this__u8e3s4, elements) {
  if (isInterface(elements, Collection)) {
    var result = ArrayList.a1(_this__u8e3s4.z() + elements.z() | 0);
    result.d1(_this__u8e3s4);
    result.d1(elements);
    return result;
  } else {
    var result_0 = ArrayList.c1(_this__u8e3s4);
    addAll(result_0, elements);
    return result_0;
  }
}
function firstOrNull(_this__u8e3s4) {
  return _this__u8e3s4.e1() ? null : _this__u8e3s4.b1(0);
}
function sorted(_this__u8e3s4) {
  if (isInterface(_this__u8e3s4, Collection)) {
    if (_this__u8e3s4.z() <= 1)
      return toList(_this__u8e3s4);
    // Inline function 'kotlin.collections.toTypedArray' call
    var tmp = copyToArray(_this__u8e3s4);
    // Inline function 'kotlin.apply' call
    var this_0 = isArray(tmp) ? tmp : THROW_CCE();
    sort(this_0);
    return asList(this_0);
  }
  // Inline function 'kotlin.apply' call
  var this_1 = toMutableList(_this__u8e3s4);
  sort_0(this_1);
  return this_1;
}
function distinct(_this__u8e3s4) {
  return toList(toMutableSet(_this__u8e3s4));
}
function plus_0(_this__u8e3s4, element) {
  var result = ArrayList.a1(_this__u8e3s4.z() + 1 | 0);
  result.d1(_this__u8e3s4);
  result.v(element);
  return result;
}
function first(_this__u8e3s4) {
  if (_this__u8e3s4.e1())
    throw NoSuchElementException.k('List is empty.');
  return _this__u8e3s4.b1(0);
}
function toList(_this__u8e3s4) {
  if (isInterface(_this__u8e3s4, Collection)) {
    var tmp;
    switch (_this__u8e3s4.z()) {
      case 0:
        tmp = emptyList();
        break;
      case 1:
        var tmp_0;
        if (isInterface(_this__u8e3s4, KtList)) {
          tmp_0 = _this__u8e3s4.b1(0);
        } else {
          tmp_0 = _this__u8e3s4.w().y();
        }

        tmp = listOf(tmp_0);
        break;
      default:
        tmp = toMutableList_0(_this__u8e3s4);
        break;
    }
    return tmp;
  }
  return optimizeReadOnlyList(toMutableList(_this__u8e3s4));
}
function first_0(_this__u8e3s4) {
  if (isInterface(_this__u8e3s4, KtList))
    return first(_this__u8e3s4);
  else {
    var iterator = _this__u8e3s4.w();
    if (!iterator.x())
      throw NoSuchElementException.k('Collection is empty.');
    return iterator.y();
  }
}
function sortedWith(_this__u8e3s4, comparator) {
  if (isInterface(_this__u8e3s4, Collection)) {
    if (_this__u8e3s4.z() <= 1)
      return toList(_this__u8e3s4);
    // Inline function 'kotlin.collections.toTypedArray' call
    var tmp = copyToArray(_this__u8e3s4);
    // Inline function 'kotlin.apply' call
    var this_0 = isArray(tmp) ? tmp : THROW_CCE();
    sortWith(this_0, comparator);
    return asList(this_0);
  }
  // Inline function 'kotlin.apply' call
  var this_1 = toMutableList(_this__u8e3s4);
  sortWith_0(this_1, comparator);
  return this_1;
}
function filterNotNullTo_0(_this__u8e3s4, destination) {
  var _iterator__ex2g4s = _this__u8e3s4.w();
  while (_iterator__ex2g4s.x()) {
    var element = _iterator__ex2g4s.y();
    if (!(element == null)) {
      destination.v(element);
    }
  }
  return destination;
}
function toMutableList(_this__u8e3s4) {
  if (isInterface(_this__u8e3s4, Collection))
    return toMutableList_0(_this__u8e3s4);
  return toCollection_0(_this__u8e3s4, ArrayList.u());
}
function toMutableSet(_this__u8e3s4) {
  var tmp;
  if (isInterface(_this__u8e3s4, Collection)) {
    tmp = LinkedHashSet.g1(_this__u8e3s4);
  } else {
    tmp = toCollection_0(_this__u8e3s4, LinkedHashSet.f1());
  }
  return tmp;
}
function toMutableList_0(_this__u8e3s4) {
  return ArrayList.c1(_this__u8e3s4);
}
function toCollection_0(_this__u8e3s4, destination) {
  var _iterator__ex2g4s = _this__u8e3s4.w();
  while (_iterator__ex2g4s.x()) {
    var item = _iterator__ex2g4s.y();
    destination.v(item);
  }
  return destination;
}
function toSet_0(_this__u8e3s4) {
  if (isInterface(_this__u8e3s4, Collection)) {
    var tmp;
    switch (_this__u8e3s4.z()) {
      case 0:
        tmp = emptySet();
        break;
      case 1:
        var tmp_0;
        if (isInterface(_this__u8e3s4, KtList)) {
          tmp_0 = _this__u8e3s4.b1(0);
        } else {
          tmp_0 = _this__u8e3s4.w().y();
        }

        tmp = setOf(tmp_0);
        break;
      default:
        tmp = toCollection_0(_this__u8e3s4, LinkedHashSet.q(mapCapacity(_this__u8e3s4.z())));
        break;
    }
    return tmp;
  }
  return optimizeReadOnlySet(toCollection_0(_this__u8e3s4, LinkedHashSet.f1()));
}
function asSequence(_this__u8e3s4) {
  // Inline function 'kotlin.sequences.Sequence' call
  return new asSequence$$inlined$Sequence$1(_this__u8e3s4);
}
function downTo(_this__u8e3s4, to) {
  return Companion_instance_8.i1(_this__u8e3s4, to, -1);
}
function coerceAtMost(_this__u8e3s4, maximumValue) {
  return _this__u8e3s4 > maximumValue ? maximumValue : _this__u8e3s4;
}
function coerceAtLeast(_this__u8e3s4, minimumValue) {
  return _this__u8e3s4 < minimumValue ? minimumValue : _this__u8e3s4;
}
function toList_0(_this__u8e3s4) {
  var it = _this__u8e3s4.w();
  if (!it.x())
    return emptyList();
  var element = it.y();
  if (!it.x())
    return listOf(element);
  var dst = ArrayList.u();
  dst.v(element);
  while (it.x()) {
    dst.v(it.y());
  }
  return dst;
}
function mapNotNull(_this__u8e3s4, transform) {
  return filterNotNull_1(new TransformingSequence(_this__u8e3s4, transform));
}
function map(_this__u8e3s4, transform) {
  return new TransformingSequence(_this__u8e3s4, transform);
}
function filterNotNull_1(_this__u8e3s4) {
  var tmp = filterNot(_this__u8e3s4, filterNotNull$lambda);
  return isInterface(tmp, Sequence) ? tmp : THROW_CCE();
}
function filterNot(_this__u8e3s4, predicate) {
  return new FilteringSequence(_this__u8e3s4, false, predicate);
}
function filterNotNull$lambda(it) {
  return it == null;
}
function take_0(_this__u8e3s4, n) {
  // Inline function 'kotlin.require' call
  if (!(n >= 0)) {
    var message = 'Requested character count ' + n + ' is less than zero.';
    throw IllegalArgumentException.o(toString_1(message));
  }
  return substring(_this__u8e3s4, 0, coerceAtMost(n, _this__u8e3s4.length));
}
function _Char___init__impl__6a9atx(value) {
  return value;
}
function _get_value__a43j40($this) {
  return $this;
}
function _Char___init__impl__6a9atx_0(code) {
  // Inline function 'kotlin.UShort.toInt' call
  var tmp$ret$0 = _UShort___get_data__impl__g0245(code) & 65535;
  return _Char___init__impl__6a9atx(tmp$ret$0);
}
function Char__compareTo_impl_ypi4mb($this, other) {
  return _get_value__a43j40($this) - _get_value__a43j40(other) | 0;
}
function Char__minus_impl_a2frrh($this, other) {
  return _get_value__a43j40($this) - _get_value__a43j40(other) | 0;
}
function Char__toInt_impl_vasixd($this) {
  return _get_value__a43j40($this);
}
function toString($this) {
  // Inline function 'kotlin.js.unsafeCast' call
  return String.fromCharCode(_get_value__a43j40($this));
}
var Companion_instance;
function Companion_getInstance() {
  return Companion_instance;
}
function toString_0(_this__u8e3s4) {
  var tmp1_elvis_lhs = _this__u8e3s4 == null ? null : toString_1(_this__u8e3s4);
  return tmp1_elvis_lhs == null ? 'null' : tmp1_elvis_lhs;
}
var Companion_instance_0;
function Companion_getInstance_0() {
  if (Companion_instance_0 === VOID)
    new Companion_0();
  return Companion_instance_0;
}
function abs(_this__u8e3s4) {
  var tmp;
  // Inline function 'kotlin.js.internal.isNegative' call
  if (_this__u8e3s4 < 0) {
    // Inline function 'kotlin.js.internal.unaryMinus' call
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    tmp = -_this__u8e3s4;
  } else {
    tmp = _this__u8e3s4;
  }
  return tmp;
}
function booleanArray(size) {
  var tmp0 = 'BooleanArray';
  // Inline function 'withType' call
  var array = fillArrayVal(Array(size), false);
  array.$type$ = tmp0;
  // Inline function 'kotlin.js.unsafeCast' call
  return array;
}
function fillArrayVal(array, initValue) {
  var inductionVariable = 0;
  var last = array.length - 1 | 0;
  if (inductionVariable <= last)
    do {
      var i = inductionVariable;
      inductionVariable = inductionVariable + 1 | 0;
      array[i] = initValue;
    }
     while (!(i === last));
  return array;
}
function charArray(size) {
  var tmp0 = 'CharArray';
  // Inline function 'withType' call
  var array = new Uint16Array(size);
  array.$type$ = tmp0;
  // Inline function 'kotlin.js.unsafeCast' call
  return array;
}
function charArrayOf(arr) {
  var tmp0 = 'CharArray';
  // Inline function 'withType' call
  var array = new Uint16Array(arr);
  array.$type$ = tmp0;
  // Inline function 'kotlin.js.unsafeCast' call
  return array;
}
function get_buf() {
  _init_properties_bitUtils_kt__nfcg4k();
  return buf;
}
var buf;
function get_bufFloat64() {
  _init_properties_bitUtils_kt__nfcg4k();
  return bufFloat64;
}
var bufFloat64;
var bufFloat32;
function get_bufInt32() {
  _init_properties_bitUtils_kt__nfcg4k();
  return bufInt32;
}
var bufInt32;
function get_lowIndex() {
  _init_properties_bitUtils_kt__nfcg4k();
  return lowIndex;
}
var lowIndex;
function get_highIndex() {
  _init_properties_bitUtils_kt__nfcg4k();
  return highIndex;
}
var highIndex;
function getNumberHashCode(obj) {
  _init_properties_bitUtils_kt__nfcg4k();
  // Inline function 'kotlin.js.jsBitwiseOr' call
  // Inline function 'kotlin.js.unsafeCast' call
  // Inline function 'kotlin.js.asDynamic' call
  if ((obj | 0) === obj) {
    return numberToInt(obj);
  }
  get_bufFloat64()[0] = obj;
  return imul_0(get_bufInt32()[get_highIndex()], 31) + get_bufInt32()[get_lowIndex()] | 0;
}
var properties_initialized_bitUtils_kt_i2bo3e;
function _init_properties_bitUtils_kt__nfcg4k() {
  if (!properties_initialized_bitUtils_kt_i2bo3e) {
    properties_initialized_bitUtils_kt_i2bo3e = true;
    buf = new ArrayBuffer(8);
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    bufFloat64 = new Float64Array(get_buf());
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    bufFloat32 = new Float32Array(get_buf());
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    bufInt32 = new Int32Array(get_buf());
    // Inline function 'kotlin.run' call
    get_bufFloat64()[0] = -1.0;
    lowIndex = !(get_bufInt32()[0] === 0) ? 1 : 0;
    highIndex = 1 - get_lowIndex() | 0;
  }
}
function get_ZERO() {
  _init_properties_boxedLong_kt__v24qrw();
  return ZERO;
}
var ZERO;
function get_ONE() {
  _init_properties_boxedLong_kt__v24qrw();
  return ONE;
}
var ONE;
function get_NEG_ONE() {
  _init_properties_boxedLong_kt__v24qrw();
  return NEG_ONE;
}
var NEG_ONE;
function get_MAX_VALUE() {
  _init_properties_boxedLong_kt__v24qrw();
  return MAX_VALUE;
}
var MAX_VALUE;
function get_MIN_VALUE() {
  _init_properties_boxedLong_kt__v24qrw();
  return MIN_VALUE;
}
var MIN_VALUE;
function get_TWO_PWR_24_() {
  _init_properties_boxedLong_kt__v24qrw();
  return TWO_PWR_24_;
}
var TWO_PWR_24_;
var longArrayClass;
function compare(_this__u8e3s4, other) {
  _init_properties_boxedLong_kt__v24qrw();
  if (equalsLong(_this__u8e3s4, other)) {
    return 0;
  }
  var thisNeg = isNegative(_this__u8e3s4);
  var otherNeg = isNegative(other);
  return thisNeg && !otherNeg ? -1 : !thisNeg && otherNeg ? 1 : isNegative(subtract(_this__u8e3s4, other)) ? -1 : 1;
}
function convertToInt(_this__u8e3s4) {
  _init_properties_boxedLong_kt__v24qrw();
  return _this__u8e3s4.y1_1;
}
function toNumber(_this__u8e3s4) {
  _init_properties_boxedLong_kt__v24qrw();
  return _this__u8e3s4.z1_1 * 4.294967296E9 + getLowBitsUnsigned(_this__u8e3s4);
}
function toStringImpl(_this__u8e3s4, radix) {
  _init_properties_boxedLong_kt__v24qrw();
  if (isZero(_this__u8e3s4)) {
    return '0';
  }
  if (isNegative(_this__u8e3s4)) {
    if (equalsLong(_this__u8e3s4, get_MIN_VALUE())) {
      var radixLong = fromInt(radix);
      var div = divide(_this__u8e3s4, radixLong);
      var rem = convertToInt(subtract(multiply(div, radixLong), _this__u8e3s4));
      var tmp = toStringImpl(div, radix);
      // Inline function 'kotlin.js.asDynamic' call
      // Inline function 'kotlin.js.unsafeCast' call
      return tmp + rem.toString(radix);
    } else {
      return '-' + toStringImpl(negate(_this__u8e3s4), radix);
    }
  }
  var digitsPerTime = radix === 2 ? 31 : radix <= 10 ? 9 : radix <= 21 ? 7 : radix <= 35 ? 6 : 5;
  var radixToPower = fromNumber(Math.pow(radix, digitsPerTime));
  var rem_0 = _this__u8e3s4;
  var result = '';
  while (true) {
    var remDiv = divide(rem_0, radixToPower);
    var intval = convertToInt(subtract(rem_0, multiply(remDiv, radixToPower)));
    // Inline function 'kotlin.js.asDynamic' call
    // Inline function 'kotlin.js.unsafeCast' call
    var digits = intval.toString(radix);
    rem_0 = remDiv;
    if (isZero(rem_0)) {
      return digits + result;
    } else {
      while (digits.length < digitsPerTime) {
        digits = '0' + digits;
      }
      result = digits + result;
    }
  }
}
function equalsLong(_this__u8e3s4, other) {
  _init_properties_boxedLong_kt__v24qrw();
  return _this__u8e3s4.z1_1 === other.z1_1 && _this__u8e3s4.y1_1 === other.y1_1;
}
function hashCode(l) {
  _init_properties_boxedLong_kt__v24qrw();
  return l.y1_1 ^ l.z1_1;
}
function fromInt(value) {
  _init_properties_boxedLong_kt__v24qrw();
  return new Long(value, value < 0 ? -1 : 0);
}
function isNegative(_this__u8e3s4) {
  _init_properties_boxedLong_kt__v24qrw();
  return _this__u8e3s4.z1_1 < 0;
}
function subtract(_this__u8e3s4, other) {
  _init_properties_boxedLong_kt__v24qrw();
  return add(_this__u8e3s4, negate(other));
}
function getLowBitsUnsigned(_this__u8e3s4) {
  _init_properties_boxedLong_kt__v24qrw();
  return _this__u8e3s4.y1_1 >= 0 ? _this__u8e3s4.y1_1 : 4.294967296E9 + _this__u8e3s4.y1_1;
}
function isZero(_this__u8e3s4) {
  _init_properties_boxedLong_kt__v24qrw();
  return _this__u8e3s4.z1_1 === 0 && _this__u8e3s4.y1_1 === 0;
}
function multiply(_this__u8e3s4, other) {
  _init_properties_boxedLong_kt__v24qrw();
  if (isZero(_this__u8e3s4)) {
    return get_ZERO();
  } else if (isZero(other)) {
    return get_ZERO();
  }
  if (equalsLong(_this__u8e3s4, get_MIN_VALUE())) {
    return isOdd(other) ? get_MIN_VALUE() : get_ZERO();
  } else if (equalsLong(other, get_MIN_VALUE())) {
    return isOdd(_this__u8e3s4) ? get_MIN_VALUE() : get_ZERO();
  }
  if (isNegative(_this__u8e3s4)) {
    var tmp;
    if (isNegative(other)) {
      tmp = multiply(negate(_this__u8e3s4), negate(other));
    } else {
      tmp = negate(multiply(negate(_this__u8e3s4), other));
    }
    return tmp;
  } else if (isNegative(other)) {
    return negate(multiply(_this__u8e3s4, negate(other)));
  }
  if (lessThan(_this__u8e3s4, get_TWO_PWR_24_()) && lessThan(other, get_TWO_PWR_24_())) {
    return fromNumber(toNumber(_this__u8e3s4) * toNumber(other));
  }
  var a48 = _this__u8e3s4.z1_1 >>> 16 | 0;
  var a32 = _this__u8e3s4.z1_1 & 65535;
  var a16 = _this__u8e3s4.y1_1 >>> 16 | 0;
  var a00 = _this__u8e3s4.y1_1 & 65535;
  var b48 = other.z1_1 >>> 16 | 0;
  var b32 = other.z1_1 & 65535;
  var b16 = other.y1_1 >>> 16 | 0;
  var b00 = other.y1_1 & 65535;
  var c48 = 0;
  var c32 = 0;
  var c16 = 0;
  var c00 = 0;
  c00 = c00 + imul_0(a00, b00) | 0;
  c16 = c16 + (c00 >>> 16 | 0) | 0;
  c00 = c00 & 65535;
  c16 = c16 + imul_0(a16, b00) | 0;
  c32 = c32 + (c16 >>> 16 | 0) | 0;
  c16 = c16 & 65535;
  c16 = c16 + imul_0(a00, b16) | 0;
  c32 = c32 + (c16 >>> 16 | 0) | 0;
  c16 = c16 & 65535;
  c32 = c32 + imul_0(a32, b00) | 0;
  c48 = c48 + (c32 >>> 16 | 0) | 0;
  c32 = c32 & 65535;
  c32 = c32 + imul_0(a16, b16) | 0;
  c48 = c48 + (c32 >>> 16 | 0) | 0;
  c32 = c32 & 65535;
  c32 = c32 + imul_0(a00, b32) | 0;
  c48 = c48 + (c32 >>> 16 | 0) | 0;
  c32 = c32 & 65535;
  c48 = c48 + (((imul_0(a48, b00) + imul_0(a32, b16) | 0) + imul_0(a16, b32) | 0) + imul_0(a00, b48) | 0) | 0;
  c48 = c48 & 65535;
  return new Long(c16 << 16 | c00, c48 << 16 | c32);
}
function negate(_this__u8e3s4) {
  _init_properties_boxedLong_kt__v24qrw();
  return add(invert(_this__u8e3s4), new Long(1, 0));
}
function fromNumber(value) {
  _init_properties_boxedLong_kt__v24qrw();
  if (isNaN_0(value)) {
    return get_ZERO();
  } else if (value <= -9.223372036854776E18) {
    return get_MIN_VALUE();
  } else if (value + 1 >= 9.223372036854776E18) {
    return get_MAX_VALUE();
  } else if (value < 0) {
    return negate(fromNumber(-value));
  } else {
    var twoPwr32 = 4.294967296E9;
    // Inline function 'kotlin.js.jsBitwiseOr' call
    var tmp = value % twoPwr32 | 0;
    // Inline function 'kotlin.js.jsBitwiseOr' call
    var tmp$ret$1 = value / twoPwr32 | 0;
    return new Long(tmp, tmp$ret$1);
  }
}
function add(_this__u8e3s4, other) {
  _init_properties_boxedLong_kt__v24qrw();
  var a48 = _this__u8e3s4.z1_1 >>> 16 | 0;
  var a32 = _this__u8e3s4.z1_1 & 65535;
  var a16 = _this__u8e3s4.y1_1 >>> 16 | 0;
  var a00 = _this__u8e3s4.y1_1 & 65535;
  var b48 = other.z1_1 >>> 16 | 0;
  var b32 = other.z1_1 & 65535;
  var b16 = other.y1_1 >>> 16 | 0;
  var b00 = other.y1_1 & 65535;
  var c48 = 0;
  var c32 = 0;
  var c16 = 0;
  var c00 = 0;
  c00 = c00 + (a00 + b00 | 0) | 0;
  c16 = c16 + (c00 >>> 16 | 0) | 0;
  c00 = c00 & 65535;
  c16 = c16 + (a16 + b16 | 0) | 0;
  c32 = c32 + (c16 >>> 16 | 0) | 0;
  c16 = c16 & 65535;
  c32 = c32 + (a32 + b32 | 0) | 0;
  c48 = c48 + (c32 >>> 16 | 0) | 0;
  c32 = c32 & 65535;
  c48 = c48 + (a48 + b48 | 0) | 0;
  c48 = c48 & 65535;
  return new Long(c16 << 16 | c00, c48 << 16 | c32);
}
function isOdd(_this__u8e3s4) {
  _init_properties_boxedLong_kt__v24qrw();
  return (_this__u8e3s4.y1_1 & 1) === 1;
}
function lessThan(_this__u8e3s4, other) {
  _init_properties_boxedLong_kt__v24qrw();
  return compare(_this__u8e3s4, other) < 0;
}
function invert(_this__u8e3s4) {
  _init_properties_boxedLong_kt__v24qrw();
  return new Long(~_this__u8e3s4.y1_1, ~_this__u8e3s4.z1_1);
}
function divide(_this__u8e3s4, other) {
  _init_properties_boxedLong_kt__v24qrw();
  if (isZero(other)) {
    throw Exception.d2('division by zero');
  } else if (isZero(_this__u8e3s4)) {
    return get_ZERO();
  }
  if (equalsLong(_this__u8e3s4, get_MIN_VALUE())) {
    if (equalsLong(other, get_ONE()) || equalsLong(other, get_NEG_ONE())) {
      return get_MIN_VALUE();
    } else if (equalsLong(other, get_MIN_VALUE())) {
      return get_ONE();
    } else {
      var halfThis = shiftRight(_this__u8e3s4, 1);
      var approx = shiftLeft(divide(halfThis, other), 1);
      if (equalsLong(approx, get_ZERO())) {
        return isNegative(other) ? get_ONE() : get_NEG_ONE();
      } else {
        var rem = subtract(_this__u8e3s4, multiply(other, approx));
        return add(approx, divide(rem, other));
      }
    }
  } else if (equalsLong(other, get_MIN_VALUE())) {
    return get_ZERO();
  }
  if (isNegative(_this__u8e3s4)) {
    var tmp;
    if (isNegative(other)) {
      tmp = divide(negate(_this__u8e3s4), negate(other));
    } else {
      tmp = negate(divide(negate(_this__u8e3s4), other));
    }
    return tmp;
  } else if (isNegative(other)) {
    return negate(divide(_this__u8e3s4, negate(other)));
  }
  var res = get_ZERO();
  var rem_0 = _this__u8e3s4;
  while (greaterThanOrEqual(rem_0, other)) {
    var approxDouble = toNumber(rem_0) / toNumber(other);
    var approx2 = Math.max(1.0, Math.floor(approxDouble));
    var log2 = Math.ceil(Math.log(approx2) / Math.LN2);
    var delta = log2 <= 48 ? 1.0 : Math.pow(2.0, log2 - 48);
    var approxRes = fromNumber(approx2);
    var approxRem = multiply(approxRes, other);
    while (isNegative(approxRem) || greaterThan(approxRem, rem_0)) {
      approx2 = approx2 - delta;
      approxRes = fromNumber(approx2);
      approxRem = multiply(approxRes, other);
    }
    if (isZero(approxRes)) {
      approxRes = get_ONE();
    }
    res = add(res, approxRes);
    rem_0 = subtract(rem_0, approxRem);
  }
  return res;
}
function shiftRight(_this__u8e3s4, numBits) {
  _init_properties_boxedLong_kt__v24qrw();
  var numBits_0 = numBits & 63;
  if (numBits_0 === 0) {
    return _this__u8e3s4;
  } else {
    if (numBits_0 < 32) {
      return new Long(_this__u8e3s4.y1_1 >>> numBits_0 | 0 | _this__u8e3s4.z1_1 << (32 - numBits_0 | 0), _this__u8e3s4.z1_1 >> numBits_0);
    } else {
      return new Long(_this__u8e3s4.z1_1 >> (numBits_0 - 32 | 0), _this__u8e3s4.z1_1 >= 0 ? 0 : -1);
    }
  }
}
function shiftLeft(_this__u8e3s4, numBits) {
  _init_properties_boxedLong_kt__v24qrw();
  var numBits_0 = numBits & 63;
  if (numBits_0 === 0) {
    return _this__u8e3s4;
  } else {
    if (numBits_0 < 32) {
      return new Long(_this__u8e3s4.y1_1 << numBits_0, _this__u8e3s4.z1_1 << numBits_0 | (_this__u8e3s4.y1_1 >>> (32 - numBits_0 | 0) | 0));
    } else {
      return new Long(0, _this__u8e3s4.y1_1 << (numBits_0 - 32 | 0));
    }
  }
}
function greaterThan(_this__u8e3s4, other) {
  _init_properties_boxedLong_kt__v24qrw();
  return compare(_this__u8e3s4, other) > 0;
}
function greaterThanOrEqual(_this__u8e3s4, other) {
  _init_properties_boxedLong_kt__v24qrw();
  return compare(_this__u8e3s4, other) >= 0;
}
function isLongArray(a) {
  _init_properties_boxedLong_kt__v24qrw();
  return isJsArray(a) && a.$type$ === 'LongArray';
}
function longArrayClass$lambda(it) {
  _init_properties_boxedLong_kt__v24qrw();
  return !(it == null) ? isLongArray(it) : false;
}
var properties_initialized_boxedLong_kt_lfwt2;
function _init_properties_boxedLong_kt__v24qrw() {
  if (!properties_initialized_boxedLong_kt_lfwt2) {
    properties_initialized_boxedLong_kt_lfwt2 = true;
    ZERO = fromInt(0);
    ONE = fromInt(1);
    NEG_ONE = fromInt(-1);
    MAX_VALUE = new Long(-1, 2147483647);
    MIN_VALUE = new Long(0, -2147483648);
    TWO_PWR_24_ = fromInt(16777216);
    // Inline function 'kotlin.js.unsafeCast' call
    var tmp = Array;
    longArrayClass = new PrimitiveKClassImpl(tmp, 'LongArray', longArrayClass$lambda);
  }
}
function charSequenceGet(a, index) {
  var tmp;
  if (isString(a)) {
    tmp = charCodeAt(a, index);
  } else {
    tmp = a.b(index);
  }
  return tmp;
}
function isString(a) {
  return typeof a === 'string';
}
function charCodeAt(_this__u8e3s4, index) {
  // Inline function 'kotlin.js.asDynamic' call
  return _this__u8e3s4.charCodeAt(index);
}
function charSequenceLength(a) {
  var tmp;
  if (isString(a)) {
    // Inline function 'kotlin.js.asDynamic' call
    // Inline function 'kotlin.js.unsafeCast' call
    tmp = a.length;
  } else {
    tmp = a.a();
  }
  return tmp;
}
function charSequenceSubSequence(a, startIndex, endIndex) {
  var tmp;
  if (isString(a)) {
    tmp = substring(a, startIndex, endIndex);
  } else {
    tmp = a.c(startIndex, endIndex);
  }
  return tmp;
}
function arrayToString(array) {
  return joinToString(array, ', ', '[', ']', VOID, VOID, arrayToString$lambda);
}
function contentEqualsInternal(_this__u8e3s4, other) {
  // Inline function 'kotlin.js.asDynamic' call
  var a = _this__u8e3s4;
  // Inline function 'kotlin.js.asDynamic' call
  var b = other;
  if (a === b)
    return true;
  if (a == null || b == null || !isArrayish(b) || a.length != b.length)
    return false;
  var inductionVariable = 0;
  var last = a.length;
  if (inductionVariable < last)
    do {
      var i = inductionVariable;
      inductionVariable = inductionVariable + 1 | 0;
      if (!equals(a[i], b[i])) {
        return false;
      }
    }
     while (inductionVariable < last);
  return true;
}
function contentHashCodeInternal(_this__u8e3s4) {
  // Inline function 'kotlin.js.asDynamic' call
  var a = _this__u8e3s4;
  if (a == null)
    return 0;
  var result = 1;
  var inductionVariable = 0;
  var last = a.length;
  if (inductionVariable < last)
    do {
      var i = inductionVariable;
      inductionVariable = inductionVariable + 1 | 0;
      result = imul_0(result, 31) + hashCode_0(a[i]) | 0;
    }
     while (inductionVariable < last);
  return result;
}
function arrayToString$lambda(it) {
  return toString_1(it);
}
function compareTo(a, b) {
  var tmp;
  switch (typeof a) {
    case 'number':
      var tmp_0;
      if (typeof b === 'number') {
        tmp_0 = doubleCompareTo(a, b);
      } else {
        if (b instanceof Long) {
          tmp_0 = doubleCompareTo(a, toNumber(b));
        } else {
          tmp_0 = primitiveCompareTo(a, b);
        }
      }

      tmp = tmp_0;
      break;
    case 'string':
    case 'boolean':
    case 'bigint':
      tmp = primitiveCompareTo(a, b);
      break;
    default:
      tmp = compareToDoNotIntrinsicify(a, b);
      break;
  }
  return tmp;
}
function doubleCompareTo(a, b) {
  var tmp;
  if (a < b) {
    tmp = -1;
  } else if (a > b) {
    tmp = 1;
  } else if (a === b) {
    var tmp_0;
    if (a !== 0) {
      tmp_0 = 0;
    } else {
      // Inline function 'kotlin.js.asDynamic' call
      var ia = 1 / a;
      var tmp_1;
      // Inline function 'kotlin.js.asDynamic' call
      if (ia === 1 / b) {
        tmp_1 = 0;
      } else {
        if (ia < 0) {
          tmp_1 = -1;
        } else {
          tmp_1 = 1;
        }
      }
      tmp_0 = tmp_1;
    }
    tmp = tmp_0;
  } else if (a !== a) {
    tmp = b !== b ? 0 : 1;
  } else {
    tmp = -1;
  }
  return tmp;
}
function primitiveCompareTo(a, b) {
  return a < b ? -1 : a > b ? 1 : 0;
}
function compareToDoNotIntrinsicify(a, b) {
  return a.d(b);
}
function identityHashCode(obj) {
  return getObjectHashCode(obj);
}
function defineProp(obj, name, getter, setter, enumerable) {
  return Object.defineProperty(obj, name, {configurable: true, get: getter, set: setter, enumerable: enumerable});
}
function getObjectHashCode(obj) {
  // Inline function 'kotlin.js.jsIn' call
  if (!('kotlinHashCodeValue$' in obj)) {
    var hash = calculateRandomHash();
    var descriptor = new Object();
    descriptor.value = hash;
    descriptor.enumerable = false;
    Object.defineProperty(obj, 'kotlinHashCodeValue$', descriptor);
  }
  // Inline function 'kotlin.js.unsafeCast' call
  return obj['kotlinHashCodeValue$'];
}
function calculateRandomHash() {
  // Inline function 'kotlin.js.jsBitwiseOr' call
  return Math.random() * 4.294967296E9 | 0;
}
function toString_1(o) {
  var tmp;
  if (o == null) {
    tmp = 'null';
  } else if (isArrayish(o)) {
    tmp = '[...]';
  } else if (!(typeof o.toString === 'function')) {
    tmp = anyToString(o);
  } else {
    // Inline function 'kotlin.js.unsafeCast' call
    tmp = o.toString();
  }
  return tmp;
}
function anyToString(o) {
  return Object.prototype.toString.call(o);
}
function equals(obj1, obj2) {
  if (obj1 == null) {
    return obj2 == null;
  }
  if (obj2 == null) {
    return false;
  }
  if (typeof obj1 === 'object' && typeof obj1.equals === 'function') {
    return obj1.equals(obj2);
  }
  if (obj1 !== obj1) {
    return obj2 !== obj2;
  }
  if (typeof obj1 === 'number' && typeof obj2 === 'number') {
    var tmp;
    if (obj1 === obj2) {
      var tmp_0;
      if (obj1 !== 0) {
        tmp_0 = true;
      } else {
        // Inline function 'kotlin.js.asDynamic' call
        var tmp_1 = 1 / obj1;
        // Inline function 'kotlin.js.asDynamic' call
        tmp_0 = tmp_1 === 1 / obj2;
      }
      tmp = tmp_0;
    } else {
      tmp = false;
    }
    return tmp;
  }
  if (isCallableReference(obj1) && isCallableReference(obj2)) {
    if (obj1 === obj2)
      return true;
    if (obj1.$id != obj2.$id)
      return false;
    if (obj1.$flags != obj2.$flags)
      return false;
    if (obj1.$arity != obj2.$arity)
      return false;
    if (obj1.$bound == null && obj2.$bound == null)
      return true;
    if (obj1.$bound === obj2.$bound)
      return true;
    if (!isJsArray(obj1.$bound) || !isJsArray(obj2.$bound))
      return false;
    // Inline function 'kotlin.js.unsafeCast' call
    var bound1 = obj1.$bound;
    // Inline function 'kotlin.js.unsafeCast' call
    var bound2 = obj2.$bound;
    return contentEqualsInternal(bound1, bound2);
  }
  return obj1 === obj2;
}
function hashCode_0(obj) {
  if (obj == null)
    return 0;
  var typeOf = typeof obj;
  var tmp;
  switch (typeOf) {
    case 'object':
      tmp = 'function' === typeof obj.hashCode ? obj.hashCode() : getObjectHashCode(obj);
      break;
    case 'function':
      tmp = isCallableReference(obj) ? getCallableReferenceHashCode(obj) : getObjectHashCode(obj);
      break;
    case 'number':
      tmp = getNumberHashCode(obj);
      break;
    case 'boolean':
      // Inline function 'kotlin.js.unsafeCast' call

      tmp = getBooleanHashCode(obj);
      break;
    case 'string':
      tmp = getStringHashCode(String(obj));
      break;
    case 'bigint':
      // Inline function 'kotlin.js.unsafeCast' call

      tmp = getBigIntHashCode(obj);
      break;
    case 'symbol':
      tmp = getSymbolHashCode(obj);
      break;
    default:
      tmp = function () {
        throw new Error('Unexpected typeof `' + typeOf + '`');
      }();
      break;
  }
  return tmp;
}
function getCallableReferenceHashCode(obj) {
  // Inline function 'kotlin.js.unsafeCast' call
  var hash = obj.$flags;
  hash = imul_0(31, hash) + hashCode_0(obj.$id) | 0;
  var tmp = imul_0(31, hash);
  var tmp0_elvis_lhs = obj.$arity;
  // Inline function 'kotlin.js.unsafeCast' call
  hash = tmp + (tmp0_elvis_lhs == null ? -1 : tmp0_elvis_lhs) | 0;
  var bound = obj.$bound;
  if (bound != null && isJsArray(bound)) {
    // Inline function 'kotlin.js.unsafeCast' call
    var boundArray = bound;
    hash = imul_0(31, hash) + contentHashCodeInternal(boundArray) | 0;
  }
  return hash;
}
function getBooleanHashCode(value) {
  return value ? 1231 : 1237;
}
function getStringHashCode(str) {
  var hash = 0;
  var length = str.length;
  var inductionVariable = 0;
  var last = length - 1 | 0;
  if (inductionVariable <= last)
    do {
      var i = inductionVariable;
      inductionVariable = inductionVariable + 1 | 0;
      // Inline function 'kotlin.js.asDynamic' call
      var code = str.charCodeAt(i);
      hash = imul_0(hash, 31) + code | 0;
    }
     while (!(i === last));
  return hash;
}
function getBigIntHashCode(value) {
  var shiftNumber = BigInt(32);
  var mask = BigInt(4.294967295E9);
  var bigNumber = abs(value);
  var hashCode = 0;
  var tmp;
  // Inline function 'kotlin.js.internal.isNegative' call
  if (value < 0) {
    tmp = -1;
  } else {
    tmp = 1;
  }
  var signum = tmp;
  $l$loop: while (true) {
    // Inline function 'kotlin.js.internal.isZero' call
    if (!!(bigNumber == 0)) {
      break $l$loop;
    }
    // Inline function 'kotlin.js.internal.and' call
    // Inline function 'kotlin.js.jsBitwiseAnd' call
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    // Inline function 'kotlin.js.internal.toNumber' call
    var self_0 = bigNumber & mask;
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    var chunk = Number(self_0);
    hashCode = imul_0(31, hashCode) + chunk | 0;
    // Inline function 'kotlin.js.internal.shr' call
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    bigNumber = bigNumber >> shiftNumber;
  }
  return imul_0(hashCode, signum);
}
function getSymbolHashCode(value) {
  var hashCodeMap = symbolIsSharable(value) ? getSymbolMap() : getSymbolWeakMap();
  var cachedHashCode = hashCodeMap.get(value);
  if (cachedHashCode !== VOID)
    return cachedHashCode;
  var hash = calculateRandomHash();
  hashCodeMap.set(value, hash);
  return hash;
}
function symbolIsSharable(symbol) {
  return Symbol.keyFor(symbol) != VOID;
}
function getSymbolMap() {
  if (symbolMap === VOID) {
    symbolMap = new Map();
  }
  return symbolMap;
}
function getSymbolWeakMap() {
  if (symbolWeakMap === VOID) {
    symbolWeakMap = new WeakMap();
  }
  return symbolWeakMap;
}
var symbolMap;
var symbolWeakMap;
function unboxIntrinsic(x) {
  // Inline function 'kotlin.error' call
  var message = 'Should be lowered';
  throw IllegalStateException.h2(toString_1(message));
}
function captureStack(instance, constructorFunction) {
  if (Error.captureStackTrace != null) {
    Error.captureStackTrace(instance, constructorFunction);
  } else {
    // Inline function 'kotlin.js.asDynamic' call
    instance.stack = (new Error()).stack;
  }
}
function protoOf(constructor) {
  return constructor.prototype;
}
function createThis(ctor, box) {
  var self_0 = Object.create(ctor.prototype);
  boxApply(self_0, box);
  return self_0;
}
function boxApply(self_0, box) {
  if (box !== VOID) {
    Object.assign(self_0, box);
  }
}
function createExternalThis(ctor, superExternalCtor, parameters, box) {
  var tmp;
  if (box === VOID) {
    tmp = ctor;
  } else {
    var newCtor = class extends ctor {}
    Object.assign(newCtor.prototype, box);
    newCtor.constructor = ctor;
    tmp = newCtor;
  }
  var selfCtor = tmp;
  return Reflect.construct(superExternalCtor, parameters, selfCtor);
}
function isUndefined(value) {
  return value === VOID;
}
function setPropertiesToThrowableInstance(this_, message, cause) {
  this_.name = Object.getPrototypeOf(this_).constructor.name;
  if (message == null) {
    var tmp;
    if (isUndefined(message)) {
      var tmp1_elvis_lhs = cause == null ? null : cause.toString();
      tmp = tmp1_elvis_lhs == null ? VOID : tmp1_elvis_lhs;
    } else {
      tmp = VOID;
    }
    this_.message = tmp;
  }
}
function noWhenBranchMatchedException() {
  throw NoWhenBranchMatchedException.l2();
}
function THROW_NPE() {
  throw NullPointerException.p2();
}
function THROW_CCE() {
  throw ClassCastException.t2();
}
function THROW_IAE(msg) {
  throw IllegalArgumentException.o(msg);
}
function ensureNotNull(v) {
  var tmp;
  if (v == null) {
    THROW_NPE();
  } else {
    tmp = v;
  }
  return tmp;
}
function jsGenerateInterfaceSymbol() {
  return generateInterfaceSymbolById();
}
function createMetadata(kind, name, defaultConstructor, associatedObjectKey, associatedObjects, suspendArity) {
  var undef = VOID;
  return {kind: kind, simpleName: name, associatedObjectKey: associatedObjectKey, associatedObjects: associatedObjects, suspendArity: suspendArity, $kClass$: undef, defaultConstructor: defaultConstructor};
}
function initMetadataForClass(ctor, name, defaultConstructor, parent, interfaces, suspendArity, associatedObjectKey, associatedObjects) {
  var kind = 'class';
  initMetadataFor(kind, ctor, name, defaultConstructor, parent, interfaces, suspendArity, associatedObjectKey, associatedObjects);
}
function initMetadataFor(kind, ctor, name, defaultConstructor, parent, interfaces, suspendArity, associatedObjectKey, associatedObjects) {
  if (!(parent == null)) {
    ctor.prototype = Object.create(parent.prototype);
    ctor.prototype.constructor = ctor;
  }
  var metadata = createMetadata(kind, name, defaultConstructor, associatedObjectKey, associatedObjects, suspendArity);
  ctor.$metadata$ = metadata;
  var prototype = ctor.prototype;
  if (!(interfaces == null)) {
    var inductionVariable = 0;
    var last = interfaces.length;
    while (inductionVariable < last) {
      var i = interfaces[inductionVariable];
      inductionVariable = inductionVariable + 1 | 0;
      Object.assign(prototype, i.prototype);
      prototype[i.Symbol] = true;
    }
  }
  if (kind === 'interface') {
    ctor.Symbol = Symbol();
  }
}
function generateInterfaceSymbolById() {
  return '#__interface_' + generateInterfaceId();
}
function generateInterfaceId() {
  if (globalInterfaceId === VOID) {
    globalInterfaceId = 0;
  }
  // Inline function 'kotlin.js.unsafeCast' call
  globalInterfaceId = globalInterfaceId + 1 | 0;
  return globalInterfaceId;
}
var globalInterfaceId;
function initMetadataForObject(ctor, name, defaultConstructor, parent, interfaces, suspendArity, associatedObjectKey, associatedObjects) {
  var kind = 'object';
  initMetadataFor(kind, ctor, name, defaultConstructor, parent, interfaces, suspendArity, associatedObjectKey, associatedObjects);
}
function initMetadataForInterface(ctor, name, defaultConstructor, parent, interfaces, suspendArity, associatedObjectKey, associatedObjects) {
  var kind = 'interface';
  initMetadataFor(kind, ctor, name, defaultConstructor, parent, interfaces, suspendArity, associatedObjectKey, associatedObjects);
}
function initMetadataForLambda(ctor, parent, interfaces, suspendArity) {
  initMetadataForClass(ctor, 'Lambda', VOID, parent, interfaces, suspendArity, VOID, VOID);
}
function initMetadataForCoroutine(ctor, parent, interfaces, suspendArity) {
  initMetadataForClass(ctor, 'Coroutine', VOID, parent, interfaces, suspendArity, VOID, VOID);
}
function initMetadataForFunctionReference(ctor, parent, interfaces, suspendArity) {
  initMetadataForClass(ctor, 'FunctionReference', VOID, parent, interfaces, suspendArity, VOID, VOID);
}
function initMetadataForCompanion(ctor, parent, interfaces, suspendArity) {
  initMetadataForObject(ctor, 'Companion', VOID, parent, interfaces, suspendArity, VOID, VOID);
}
function numberToInt(a) {
  var tmp;
  if (a instanceof Long) {
    tmp = convertToInt(a);
  } else {
    tmp = doubleToInt(a);
  }
  return tmp;
}
function doubleToInt(a) {
  var tmp;
  if (a > 2147483647) {
    tmp = 2147483647;
  } else if (a < -2147483648) {
    tmp = -2147483648;
  } else {
    // Inline function 'kotlin.js.jsBitwiseOr' call
    tmp = a | 0;
  }
  return tmp;
}
function toShort(a) {
  // Inline function 'kotlin.js.unsafeCast' call
  return a << 16 >> 16;
}
function numberToChar(a) {
  // Inline function 'kotlin.toUShort' call
  var this_0 = numberToInt(a);
  var tmp$ret$0 = _UShort___init__impl__jigrne(toShort(this_0));
  return _Char___init__impl__6a9atx_0(tmp$ret$0);
}
function numberRangeToNumber(start, endInclusive) {
  return new IntRange(start, endInclusive);
}
function get_propertyRefClassMetadataCache() {
  _init_properties_reflectRuntime_kt__5r4uu3();
  return propertyRefClassMetadataCache;
}
var propertyRefClassMetadataCache;
function metadataObject() {
  _init_properties_reflectRuntime_kt__5r4uu3();
  return createMetadata('class', VOID, VOID, VOID, VOID, VOID);
}
function getPropertyCallableRef(name, paramCount, superType, getter, setter, linkageError) {
  _init_properties_reflectRuntime_kt__5r4uu3();
  getter.get = getter;
  getter.set = setter;
  getter.callableName = name;
  // Inline function 'kotlin.js.unsafeCast' call
  return getPropertyRefClass(getter, getKPropMetadata(paramCount, setter), superType);
}
function getPropertyRefClass(obj, metadata, superType) {
  _init_properties_reflectRuntime_kt__5r4uu3();
  obj.$metadata$ = metadata;
  obj.constructor = obj;
  var symbol = superType.Symbol;
  if (symbol != null) {
    // Inline function 'kotlin.js.asDynamic' call
    obj[symbol] = true;
  }
  Object.assign(obj, superType.prototype);
  return obj;
}
function getKPropMetadata(paramCount, setter) {
  _init_properties_reflectRuntime_kt__5r4uu3();
  return get_propertyRefClassMetadataCache()[paramCount][setter == null ? 0 : 1];
}
function constructCallableReference(callable, arity, flags, signatureId, name, bounds) {
  _init_properties_reflectRuntime_kt__5r4uu3();
  callable.callableName = name;
  callable.$flags = flags;
  callable.$arity = arity;
  callable.$id = signatureId;
  callable.$bound = bounds;
  return callable;
}
var properties_initialized_reflectRuntime_kt_inkhwd;
function _init_properties_reflectRuntime_kt__5r4uu3() {
  if (!properties_initialized_reflectRuntime_kt_inkhwd) {
    properties_initialized_reflectRuntime_kt_inkhwd = true;
    // Inline function 'kotlin.arrayOf' call
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    var tmp = [metadataObject(), metadataObject()];
    // Inline function 'kotlin.arrayOf' call
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    var tmp_0 = [metadataObject(), metadataObject()];
    // Inline function 'kotlin.arrayOf' call
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    // Inline function 'kotlin.arrayOf' call
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    propertyRefClassMetadataCache = [tmp, tmp_0, [metadataObject(), metadataObject()]];
  }
}
function isArrayish(o) {
  return isJsArray(o) || isView(o);
}
function isJsArray(obj) {
  // Inline function 'kotlin.js.unsafeCast' call
  return Array.isArray(obj);
}
function isCallableReference(value) {
  return typeof value === 'function' && value.$flags != null && value.$arity != null;
}
function isInterface(obj, iface) {
  return obj[iface.Symbol] === true;
}
function isArray(obj) {
  var tmp;
  if (isJsArray(obj)) {
    // Inline function 'kotlin.js.asDynamic' call
    tmp = !obj.$type$;
  } else {
    tmp = false;
  }
  return tmp;
}
function isNumber(a) {
  var tmp;
  if (typeof a === 'number') {
    tmp = true;
  } else {
    tmp = a instanceof Long;
  }
  return tmp;
}
function isComparable(value) {
  var type = typeof value;
  return type === 'string' || type === 'boolean' || isNumber(value) || isInterface(value, Comparable);
}
function isCharSequence(value) {
  return typeof value === 'string' || isInterface(value, CharSequence);
}
function get_VOID() {
  _init_properties_void_kt__3zg9as();
  return VOID;
}
var VOID;
var properties_initialized_void_kt_e4ret2;
function _init_properties_void_kt__3zg9as() {
  if (!properties_initialized_void_kt_e4ret2) {
    properties_initialized_void_kt_e4ret2 = true;
    VOID = void 0;
  }
}
function copyOf(_this__u8e3s4, newSize) {
  // Inline function 'kotlin.require' call
  if (!(newSize >= 0)) {
    var message = 'Invalid new array size: ' + newSize + '.';
    throw IllegalArgumentException.o(toString_1(message));
  }
  var size = _this__u8e3s4.length;
  var tmp;
  if (newSize < 16 || size < 16) {
    tmp = fillFrom(_this__u8e3s4, new Int32Array(newSize));
  } else if (newSize > size) {
    // Inline function 'kotlin.also' call
    var this_0 = new Int32Array(newSize);
    // Inline function 'kotlin.js.asDynamic' call
    this_0.set(_this__u8e3s4);
    tmp = this_0;
  } else {
    // Inline function 'kotlin.js.asDynamic' call
    tmp = _this__u8e3s4.slice(0, newSize);
  }
  return tmp;
}
function copyOf_0(_this__u8e3s4, newSize) {
  // Inline function 'kotlin.require' call
  if (!(newSize >= 0)) {
    var message = 'Invalid new array size: ' + newSize + '.';
    throw IllegalArgumentException.o(toString_1(message));
  }
  return arrayCopyResize(_this__u8e3s4, newSize, null);
}
function asList(_this__u8e3s4) {
  // Inline function 'kotlin.js.unsafeCast' call
  // Inline function 'kotlin.js.asDynamic' call
  return ArrayList.u2(_this__u8e3s4);
}
function sort(_this__u8e3s4) {
  if (_this__u8e3s4.length > 1) {
    sortArray(_this__u8e3s4);
  }
}
function sortWith(_this__u8e3s4, comparator) {
  if (_this__u8e3s4.length > 1) {
    sortArrayWith(_this__u8e3s4, comparator);
  }
}
function digitToIntImpl(_this__u8e3s4) {
  // Inline function 'kotlin.code' call
  var ch = Char__toInt_impl_vasixd(_this__u8e3s4);
  var index = binarySearchRange(Digit_getInstance().v2_1, ch);
  var diff = ch - Digit_getInstance().v2_1[index] | 0;
  return diff < 10 ? diff : -1;
}
function binarySearchRange(array, needle) {
  var bottom = 0;
  var top = array.length - 1 | 0;
  var middle = -1;
  var value = 0;
  while (bottom <= top) {
    middle = (bottom + top | 0) / 2 | 0;
    value = array[middle];
    if (needle > value)
      bottom = middle + 1 | 0;
    else if (needle === value)
      return middle;
    else
      top = middle - 1 | 0;
  }
  return middle - (needle < value ? 1 : 0) | 0;
}
var Digit_instance;
function Digit_getInstance() {
  if (Digit_instance === VOID)
    new Digit();
  return Digit_instance;
}
function isWhitespaceImpl(_this__u8e3s4) {
  // Inline function 'kotlin.code' call
  var ch = Char__toInt_impl_vasixd(_this__u8e3s4);
  return (9 <= ch ? ch <= 13 : false) || (28 <= ch ? ch <= 32 : false) || ch === 160 || (ch > 4096 && (ch === 5760 || (8192 <= ch ? ch <= 8202 : false) || ch === 8232 || ch === 8233 || ch === 8239 || ch === 8287 || ch === 12288));
}
function isNaN_0(_this__u8e3s4) {
  return !(_this__u8e3s4 === _this__u8e3s4);
}
function takeHighestOneBit(_this__u8e3s4) {
  var tmp;
  if (_this__u8e3s4 === 0) {
    tmp = 0;
  } else {
    // Inline function 'kotlin.countLeadingZeroBits' call
    tmp = 1 << (31 - clz32(_this__u8e3s4) | 0);
  }
  return tmp;
}
var Unit_instance;
function Unit_getInstance() {
  return Unit_instance;
}
function copyToArray(collection) {
  var tmp;
  // Inline function 'kotlin.js.asDynamic' call
  if (collection.toArray !== undefined) {
    // Inline function 'kotlin.js.asDynamic' call
    // Inline function 'kotlin.js.unsafeCast' call
    tmp = collection.toArray();
  } else {
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    tmp = collectionToArray(collection);
  }
  return tmp;
}
function checkIndexOverflow(index) {
  if (index < 0) {
    throwIndexOverflow();
  }
  return index;
}
function collectionToArray(collection) {
  return collectionToArrayCommonImpl(collection);
}
function listOf(element) {
  // Inline function 'kotlin.arrayOf' call
  // Inline function 'kotlin.js.unsafeCast' call
  // Inline function 'kotlin.js.asDynamic' call
  var tmp$ret$0 = [element];
  return ArrayList.u2(tmp$ret$0);
}
function mapOf(pair) {
  return hashMapOf([pair]);
}
function checkCountOverflow(count) {
  if (count < 0) {
    throwCountOverflow();
  }
  return count;
}
function sort_0(_this__u8e3s4) {
  collectionsSort(_this__u8e3s4, naturalOrder());
}
function sortWith_0(_this__u8e3s4, comparator) {
  collectionsSort(_this__u8e3s4, comparator);
}
function setOf(element) {
  return hashSetOf([element]);
}
function mapCapacity(expectedSize) {
  return expectedSize;
}
function collectionsSort(list, comparator) {
  if (list.z() <= 1)
    return Unit_instance;
  var array = copyToArray(list);
  sortArrayWith(array, comparator);
  var inductionVariable = 0;
  var last = array.length;
  if (inductionVariable < last)
    do {
      var i = inductionVariable;
      inductionVariable = inductionVariable + 1 | 0;
      list.w2(i, array[i]);
    }
     while (inductionVariable < last);
}
function arrayOfUninitializedElements(capacity) {
  // Inline function 'kotlin.require' call
  if (!(capacity >= 0)) {
    var message = 'capacity must be non-negative.';
    throw IllegalArgumentException.o(toString_1(message));
  }
  // Inline function 'kotlin.arrayOfNulls' call
  // Inline function 'kotlin.js.unsafeCast' call
  // Inline function 'kotlin.js.asDynamic' call
  return Array(capacity);
}
function resetRange(_this__u8e3s4, fromIndex, toIndex) {
  // Inline function 'kotlin.js.nativeFill' call
  // Inline function 'kotlin.js.asDynamic' call
  _this__u8e3s4.fill(null, fromIndex, toIndex);
}
function copyOfUninitializedElements(_this__u8e3s4, newSize) {
  // Inline function 'kotlin.js.unsafeCast' call
  // Inline function 'kotlin.js.asDynamic' call
  return copyOf_0(_this__u8e3s4, newSize);
}
var Companion_instance_1;
function Companion_getInstance_1() {
  if (Companion_instance_1 === VOID)
    new Companion_1();
  return Companion_instance_1;
}
function increaseLength($this, amount) {
  var previous = $this.z();
  // Inline function 'kotlin.js.asDynamic' call
  $this.s_1.length = $this.z() + amount | 0;
  return previous;
}
function rangeCheck($this, index) {
  // Inline function 'kotlin.apply' call
  Companion_instance_4.p3(index, $this.z());
  return index;
}
function insertionRangeCheck($this, index) {
  // Inline function 'kotlin.apply' call
  Companion_instance_4.o3(index, $this.z());
  return index;
}
var _stableSortingIsSupported;
function sortArrayWith(array, comparator) {
  if (getStableSortingIsSupported()) {
    var comparison = sortArrayWith$lambda(comparator);
    // Inline function 'kotlin.js.asDynamic' call
    array.sort(comparison);
  } else {
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    mergeSort(array, 0, get_lastIndex(array), comparator);
  }
}
function sortArray(array) {
  if (getStableSortingIsSupported()) {
    var comparison = sortArray$lambda;
    // Inline function 'kotlin.js.asDynamic' call
    array.sort(comparison);
  } else {
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    mergeSort(array, 0, get_lastIndex(array), naturalOrder());
  }
}
function getStableSortingIsSupported() {
  var tmp0_safe_receiver = _stableSortingIsSupported;
  if (tmp0_safe_receiver == null)
    null;
  else {
    // Inline function 'kotlin.let' call
    return tmp0_safe_receiver;
  }
  _stableSortingIsSupported = false;
  // Inline function 'kotlin.js.unsafeCast' call
  var array = [];
  var inductionVariable = 0;
  if (inductionVariable < 600)
    do {
      var index = inductionVariable;
      inductionVariable = inductionVariable + 1 | 0;
      // Inline function 'kotlin.js.asDynamic' call
      array.push(index);
    }
     while (inductionVariable < 600);
  var comparison = getStableSortingIsSupported$lambda;
  // Inline function 'kotlin.js.asDynamic' call
  array.sort(comparison);
  var inductionVariable_0 = 1;
  var last = array.length;
  if (inductionVariable_0 < last)
    do {
      var index_0 = inductionVariable_0;
      inductionVariable_0 = inductionVariable_0 + 1 | 0;
      var a = array[index_0 - 1 | 0];
      var b = array[index_0];
      if ((a & 3) === (b & 3) && a >= b)
        return false;
    }
     while (inductionVariable_0 < last);
  _stableSortingIsSupported = true;
  return true;
}
function mergeSort(array, start, endInclusive, comparator) {
  // Inline function 'kotlin.arrayOfNulls' call
  var size = array.length;
  // Inline function 'kotlin.js.unsafeCast' call
  // Inline function 'kotlin.js.asDynamic' call
  var buffer = Array(size);
  var result = mergeSort_0(array, buffer, start, endInclusive, comparator);
  if (!(result === array)) {
    var inductionVariable = start;
    if (inductionVariable <= endInclusive)
      do {
        var i = inductionVariable;
        inductionVariable = inductionVariable + 1 | 0;
        array[i] = result[i];
      }
       while (!(i === endInclusive));
  }
}
function mergeSort_0(array, buffer, start, end, comparator) {
  if (start === end) {
    return array;
  }
  var median = (start + end | 0) / 2 | 0;
  var left = mergeSort_0(array, buffer, start, median, comparator);
  var right = mergeSort_0(array, buffer, median + 1 | 0, end, comparator);
  var target = left === buffer ? array : buffer;
  var leftIndex = start;
  var rightIndex = median + 1 | 0;
  var inductionVariable = start;
  if (inductionVariable <= end)
    do {
      var i = inductionVariable;
      inductionVariable = inductionVariable + 1 | 0;
      if (leftIndex <= median && rightIndex <= end) {
        var leftValue = left[leftIndex];
        var rightValue = right[rightIndex];
        if (comparator.compare(leftValue, rightValue) <= 0) {
          target[i] = leftValue;
          leftIndex = leftIndex + 1 | 0;
        } else {
          target[i] = rightValue;
          rightIndex = rightIndex + 1 | 0;
        }
      } else if (leftIndex <= median) {
        target[i] = left[leftIndex];
        leftIndex = leftIndex + 1 | 0;
      } else {
        target[i] = right[rightIndex];
        rightIndex = rightIndex + 1 | 0;
      }
    }
     while (!(i === end));
  return target;
}
function sortArrayWith$lambda($comparator) {
  return (a, b) => $comparator.compare(a, b);
}
function sortArray$lambda(a, b) {
  return compareTo(a, b);
}
function getStableSortingIsSupported$lambda(a, b) {
  return (a & 3) - (b & 3) | 0;
}
function init_kotlin_collections_HashMap(_this__u8e3s4) {
  _this__u8e3s4.s4_1 = null;
}
function init_kotlin_collections_HashSet(_this__u8e3s4) {
}
function computeHashSize($this, capacity) {
  return takeHighestOneBit(imul_0(coerceAtLeast(capacity, 1), 3));
}
function computeShift($this, hashSize) {
  // Inline function 'kotlin.countLeadingZeroBits' call
  return clz32(hashSize) + 1 | 0;
}
function checkForComodification($this) {
  if (!($this.g6_1.c5_1 === $this.i6_1))
    throw ConcurrentModificationException.f6('The backing map has been modified after this entry was obtained.');
}
function _get_capacity__a9k9f3($this) {
  return $this.v4_1.length;
}
function _get_hashSize__tftcho($this) {
  return $this.y4_1.length;
}
function registerModification($this) {
  $this.c5_1 = $this.c5_1 + 1 | 0;
}
function ensureExtraCapacity($this, n) {
  if (shouldCompact($this, n)) {
    compact($this, true);
  } else {
    ensureCapacity($this, $this.a5_1 + n | 0);
  }
}
function shouldCompact($this, extraCapacity) {
  var spareCapacity = _get_capacity__a9k9f3($this) - $this.a5_1 | 0;
  var gaps = $this.a5_1 - $this.z() | 0;
  return spareCapacity < extraCapacity && (gaps + spareCapacity | 0) >= extraCapacity && gaps >= (_get_capacity__a9k9f3($this) / 4 | 0);
}
function ensureCapacity($this, minCapacity) {
  if (minCapacity < 0)
    throw RuntimeException.l6('too many elements');
  if (minCapacity > _get_capacity__a9k9f3($this)) {
    var newSize = Companion_instance_4.m6(_get_capacity__a9k9f3($this), minCapacity);
    $this.v4_1 = copyOfUninitializedElements($this.v4_1, newSize);
    var tmp = $this;
    var tmp0_safe_receiver = $this.w4_1;
    tmp.w4_1 = tmp0_safe_receiver == null ? null : copyOfUninitializedElements(tmp0_safe_receiver, newSize);
    $this.x4_1 = copyOf($this.x4_1, newSize);
    var newHashSize = computeHashSize(Companion_instance_2, newSize);
    if (newHashSize > _get_hashSize__tftcho($this)) {
      rehash($this, newHashSize);
    }
  }
}
function allocateValuesArray($this) {
  var curValuesArray = $this.w4_1;
  if (!(curValuesArray == null))
    return curValuesArray;
  var newValuesArray = arrayOfUninitializedElements(_get_capacity__a9k9f3($this));
  $this.w4_1 = newValuesArray;
  return newValuesArray;
}
function hash($this, key) {
  return key == null ? 0 : imul_0(hashCode_0(key), -1640531527) >>> $this.b5_1 | 0;
}
function compact($this, updateHashArray) {
  var i = 0;
  var j = 0;
  var valuesArray = $this.w4_1;
  while (i < $this.a5_1) {
    var hash = $this.x4_1[i];
    if (hash >= 0) {
      $this.v4_1[j] = $this.v4_1[i];
      if (!(valuesArray == null)) {
        valuesArray[j] = valuesArray[i];
      }
      if (updateHashArray) {
        $this.x4_1[j] = hash;
        $this.y4_1[hash] = j + 1 | 0;
      }
      j = j + 1 | 0;
    }
    i = i + 1 | 0;
  }
  resetRange($this.v4_1, j, $this.a5_1);
  if (valuesArray == null)
    null;
  else {
    resetRange(valuesArray, j, $this.a5_1);
  }
  $this.a5_1 = j;
}
function rehash($this, newHashSize) {
  registerModification($this);
  if ($this.a5_1 > $this.d5_1) {
    compact($this, false);
  }
  $this.y4_1 = new Int32Array(newHashSize);
  $this.b5_1 = computeShift(Companion_instance_2, newHashSize);
  var i = 0;
  while (i < $this.a5_1) {
    var _unary__edvuaz = i;
    i = _unary__edvuaz + 1 | 0;
    if (!putRehash($this, _unary__edvuaz)) {
      throw IllegalStateException.h2('This cannot happen with fixed magic multiplier and grow-only hash array. Have object hashCodes changed?');
    }
  }
}
function putRehash($this, i) {
  var hash_0 = hash($this, $this.v4_1[i]);
  var probesLeft = $this.z4_1;
  while (true) {
    var index = $this.y4_1[hash_0];
    if (index === 0) {
      $this.y4_1[hash_0] = i + 1 | 0;
      $this.x4_1[i] = hash_0;
      return true;
    }
    probesLeft = probesLeft - 1 | 0;
    if (probesLeft < 0)
      return false;
    var _unary__edvuaz = hash_0;
    hash_0 = _unary__edvuaz - 1 | 0;
    if (_unary__edvuaz === 0)
      hash_0 = _get_hashSize__tftcho($this) - 1 | 0;
  }
}
function findKey($this, key) {
  var hash_0 = hash($this, key);
  var probesLeft = $this.z4_1;
  while (true) {
    var index = $this.y4_1[hash_0];
    if (index === 0)
      return -1;
    if (equals($this.v4_1[index - 1 | 0], key))
      return index - 1 | 0;
    probesLeft = probesLeft - 1 | 0;
    if (probesLeft < 0)
      return -1;
    var _unary__edvuaz = hash_0;
    hash_0 = _unary__edvuaz - 1 | 0;
    if (_unary__edvuaz === 0)
      hash_0 = _get_hashSize__tftcho($this) - 1 | 0;
  }
}
function addKey($this, key) {
  $this.t5();
  retry: while (true) {
    var hash_0 = hash($this, key);
    var tentativeMaxProbeDistance = coerceAtMost(imul_0($this.z4_1, 2), _get_hashSize__tftcho($this) / 2 | 0);
    var probeDistance = 0;
    while (true) {
      var index = $this.y4_1[hash_0];
      if (index === 0) {
        if ($this.a5_1 >= _get_capacity__a9k9f3($this)) {
          ensureExtraCapacity($this, 1);
          continue retry;
        }
        var _unary__edvuaz = $this.a5_1;
        $this.a5_1 = _unary__edvuaz + 1 | 0;
        var putIndex = _unary__edvuaz;
        $this.v4_1[putIndex] = key;
        $this.x4_1[putIndex] = hash_0;
        $this.y4_1[hash_0] = putIndex + 1 | 0;
        $this.d5_1 = $this.d5_1 + 1 | 0;
        registerModification($this);
        if (probeDistance > $this.z4_1)
          $this.z4_1 = probeDistance;
        return putIndex;
      }
      if (equals($this.v4_1[index - 1 | 0], key)) {
        return -index | 0;
      }
      probeDistance = probeDistance + 1 | 0;
      if (probeDistance > tentativeMaxProbeDistance) {
        rehash($this, imul_0(_get_hashSize__tftcho($this), 2));
        continue retry;
      }
      var _unary__edvuaz_0 = hash_0;
      hash_0 = _unary__edvuaz_0 - 1 | 0;
      if (_unary__edvuaz_0 === 0)
        hash_0 = _get_hashSize__tftcho($this) - 1 | 0;
    }
  }
}
function contentEquals($this, other) {
  return $this.d5_1 === other.z() && $this.s5(other.q1());
}
var Companion_instance_2;
function Companion_getInstance_2() {
  return Companion_instance_2;
}
var EmptyHolder_instance;
function EmptyHolder_getInstance() {
  if (EmptyHolder_instance === VOID)
    new EmptyHolder();
  return EmptyHolder_instance;
}
function init_kotlin_collections_LinkedHashMap(_this__u8e3s4) {
}
function init_kotlin_collections_LinkedHashSet(_this__u8e3s4) {
}
function init_kotlin_UnsupportedOperationException(_this__u8e3s4) {
  captureStack(_this__u8e3s4, _this__u8e3s4.l4_1);
}
function init_kotlin_IllegalArgumentException(_this__u8e3s4) {
  captureStack(_this__u8e3s4, _this__u8e3s4.n_1);
}
function init_kotlin_RuntimeException(_this__u8e3s4) {
  captureStack(_this__u8e3s4, _this__u8e3s4.k6_1);
}
function init_kotlin_Exception(_this__u8e3s4) {
  captureStack(_this__u8e3s4, _this__u8e3s4.c2_1);
}
function init_kotlin_NoSuchElementException(_this__u8e3s4) {
  captureStack(_this__u8e3s4, _this__u8e3s4.j_1);
}
function init_kotlin_IndexOutOfBoundsException(_this__u8e3s4) {
  captureStack(_this__u8e3s4, _this__u8e3s4.i8_1);
}
function init_kotlin_IllegalStateException(_this__u8e3s4) {
  captureStack(_this__u8e3s4, _this__u8e3s4.g2_1);
}
function init_kotlin_ConcurrentModificationException(_this__u8e3s4) {
  captureStack(_this__u8e3s4, _this__u8e3s4.e6_1);
}
function init_kotlin_ArithmeticException(_this__u8e3s4) {
  captureStack(_this__u8e3s4, _this__u8e3s4.o8_1);
}
function init_kotlin_NumberFormatException(_this__u8e3s4) {
  captureStack(_this__u8e3s4, _this__u8e3s4.u8_1);
}
function init_kotlin_NoWhenBranchMatchedException(_this__u8e3s4) {
  captureStack(_this__u8e3s4, _this__u8e3s4.k2_1);
}
function init_kotlin_NullPointerException(_this__u8e3s4) {
  captureStack(_this__u8e3s4, _this__u8e3s4.o2_1);
}
function init_kotlin_ClassCastException(_this__u8e3s4) {
  captureStack(_this__u8e3s4, _this__u8e3s4.s2_1);
}
function fillFrom(src, dst) {
  var srcLen = src.length;
  var dstLen = dst.length;
  var index = 0;
  // Inline function 'kotlin.js.unsafeCast' call
  var arr = dst;
  while (index < srcLen && index < dstLen) {
    var tmp = index;
    var _unary__edvuaz = index;
    index = _unary__edvuaz + 1 | 0;
    arr[tmp] = src[_unary__edvuaz];
  }
  return dst;
}
function arrayCopyResize(source, newSize, defaultValue) {
  // Inline function 'kotlin.js.unsafeCast' call
  var result = source.slice(0, newSize);
  // Inline function 'kotlin.copyArrayType' call
  if (source.$type$ !== undefined) {
    result.$type$ = source.$type$;
  }
  var index = source.length;
  if (newSize > index) {
    // Inline function 'kotlin.js.asDynamic' call
    result.length = newSize;
    while (index < newSize) {
      var _unary__edvuaz = index;
      index = _unary__edvuaz + 1 | 0;
      result[_unary__edvuaz] = defaultValue;
    }
  }
  return result;
}
function lazy(initializer) {
  return new UnsafeLazyImpl(initializer);
}
function roundToInt(_this__u8e3s4) {
  var tmp;
  if (isNaN_0(_this__u8e3s4)) {
    throw IllegalArgumentException.o('Cannot round NaN value.');
  } else if (_this__u8e3s4 > 2147483647) {
    tmp = 2147483647;
  } else if (_this__u8e3s4 < -2147483648) {
    tmp = -2147483648;
  } else {
    tmp = numberToInt(Math.round(_this__u8e3s4));
  }
  return tmp;
}
function reset(_this__u8e3s4) {
  _this__u8e3s4.lastIndex = 0;
}
function uppercaseChar(_this__u8e3s4) {
  // Inline function 'kotlin.text.uppercase' call
  // Inline function 'kotlin.js.asDynamic' call
  // Inline function 'kotlin.js.unsafeCast' call
  var uppercase = toString(_this__u8e3s4).toUpperCase();
  return uppercase.length > 1 ? _this__u8e3s4 : charCodeAt(uppercase, 0);
}
function isWhitespace(_this__u8e3s4) {
  return isWhitespaceImpl(_this__u8e3s4);
}
function checkRadix(radix) {
  if (!(2 <= radix ? radix <= 36 : false)) {
    throw IllegalArgumentException.o('radix ' + radix + ' was not in valid range 2..36');
  }
  return radix;
}
function toInt(_this__u8e3s4) {
  var tmp0_elvis_lhs = toIntOrNull(_this__u8e3s4);
  var tmp;
  if (tmp0_elvis_lhs == null) {
    numberFormatError(_this__u8e3s4);
  } else {
    tmp = tmp0_elvis_lhs;
  }
  return tmp;
}
function toDouble(_this__u8e3s4) {
  // Inline function 'kotlin.js.asDynamic' call
  // Inline function 'kotlin.js.unsafeCast' call
  // Inline function 'kotlin.also' call
  var this_0 = +_this__u8e3s4;
  if (isNaN_0(this_0) && !isNaN_1(_this__u8e3s4) || (this_0 === 0.0 && isBlank(_this__u8e3s4))) {
    numberFormatError(_this__u8e3s4);
  }
  return this_0;
}
function toString_2(_this__u8e3s4, radix) {
  // Inline function 'kotlin.js.asDynamic' call
  return _this__u8e3s4.toString(checkRadix(radix));
}
function toInt_0(_this__u8e3s4, radix) {
  var tmp0_elvis_lhs = toIntOrNull_0(_this__u8e3s4, radix);
  var tmp;
  if (tmp0_elvis_lhs == null) {
    numberFormatError(_this__u8e3s4);
  } else {
    tmp = tmp0_elvis_lhs;
  }
  return tmp;
}
function digitOf(char, radix) {
  // Inline function 'kotlin.let' call
  var it = Char__compareTo_impl_ypi4mb(char, _Char___init__impl__6a9atx(48)) >= 0 && Char__compareTo_impl_ypi4mb(char, _Char___init__impl__6a9atx(57)) <= 0 ? Char__minus_impl_a2frrh(char, _Char___init__impl__6a9atx(48)) : Char__compareTo_impl_ypi4mb(char, _Char___init__impl__6a9atx(65)) >= 0 && Char__compareTo_impl_ypi4mb(char, _Char___init__impl__6a9atx(90)) <= 0 ? Char__minus_impl_a2frrh(char, _Char___init__impl__6a9atx(65)) + 10 | 0 : Char__compareTo_impl_ypi4mb(char, _Char___init__impl__6a9atx(97)) >= 0 && Char__compareTo_impl_ypi4mb(char, _Char___init__impl__6a9atx(122)) <= 0 ? Char__minus_impl_a2frrh(char, _Char___init__impl__6a9atx(97)) + 10 | 0 : Char__compareTo_impl_ypi4mb(char, _Char___init__impl__6a9atx(128)) < 0 ? -1 : Char__compareTo_impl_ypi4mb(char, _Char___init__impl__6a9atx(65313)) >= 0 && Char__compareTo_impl_ypi4mb(char, _Char___init__impl__6a9atx(65338)) <= 0 ? Char__minus_impl_a2frrh(char, _Char___init__impl__6a9atx(65313)) + 10 | 0 : Char__compareTo_impl_ypi4mb(char, _Char___init__impl__6a9atx(65345)) >= 0 && Char__compareTo_impl_ypi4mb(char, _Char___init__impl__6a9atx(65370)) <= 0 ? Char__minus_impl_a2frrh(char, _Char___init__impl__6a9atx(65345)) + 10 | 0 : digitToIntImpl(char);
  return it >= radix ? -1 : it;
}
function isNaN_1(_this__u8e3s4) {
  // Inline function 'kotlin.text.lowercase' call
  // Inline function 'kotlin.js.asDynamic' call
  switch (_this__u8e3s4.toLowerCase()) {
    case 'nan':
    case '+nan':
    case '-nan':
      return true;
    default:
      return false;
  }
}
function initStickyPattern($this) {
  var tmp0_elvis_lhs = $this.j9_1;
  var tmp;
  if (tmp0_elvis_lhs == null) {
    // Inline function 'kotlin.also' call
    var this_0 = new RegExp($this.g9_1, toFlags($this.h9_1, 'yu'));
    $this.j9_1 = this_0;
    tmp = this_0;
  } else {
    tmp = tmp0_elvis_lhs;
  }
  return tmp;
}
function initMatchesEntirePattern($this) {
  var tmp0_elvis_lhs = $this.k9_1;
  var tmp;
  if (tmp0_elvis_lhs == null) {
    // Inline function 'kotlin.run' call
    var tmp_0;
    if (startsWith_1($this.g9_1, _Char___init__impl__6a9atx(94)) && endsWith($this.g9_1, _Char___init__impl__6a9atx(36))) {
      tmp_0 = $this.i9_1;
    } else {
      return new RegExp('^' + trimEnd(trimStart($this.g9_1, charArrayOf([_Char___init__impl__6a9atx(94)])), charArrayOf([_Char___init__impl__6a9atx(36)])) + '$', toFlags($this.h9_1, 'gu'));
    }
    // Inline function 'kotlin.also' call
    var this_0 = tmp_0;
    $this.k9_1 = this_0;
    tmp = this_0;
  } else {
    tmp = tmp0_elvis_lhs;
  }
  return tmp;
}
var Companion_instance_3;
function Companion_getInstance_3() {
  if (Companion_instance_3 === VOID)
    new Companion_3();
  return Companion_instance_3;
}
function Regex$findAll$lambda(this$0, $input, $startIndex) {
  return () => this$0.p9($input, $startIndex);
}
function Regex$findAll$lambda_0(match) {
  return match.y();
}
function Regex$replace$lambda($replacement) {
  return (it) => substituteGroupRefs(it, $replacement);
}
var static_init_called;
function static_init() {
  if (static_init_called)
    return Unit_instance;
  static_init_called = true;
  RegexOption_IGNORE_CASE_instance = new RegexOption('IGNORE_CASE', 0, 'i');
  RegexOption_MULTILINE_instance = new RegexOption('MULTILINE', 1, 'm');
}
var RegexOption_IGNORE_CASE_instance;
var RegexOption_MULTILINE_instance;
function toFlags(_this__u8e3s4, prepend) {
  return joinToString_0(_this__u8e3s4, '', prepend, VOID, VOID, VOID, toFlags$lambda);
}
function findNext(_this__u8e3s4, input, from, nextPattern) {
  _this__u8e3s4.lastIndex = from;
  var match = _this__u8e3s4.exec(input);
  if (match == null)
    return null;
  var range = numberRangeToNumber(match.index, _this__u8e3s4.lastIndex - 1 | 0);
  return new findNext$1(range, match, nextPattern, input);
}
function substituteGroupRefs(match, replacement) {
  var index = 0;
  var result = StringBuilder.f();
  while (index < replacement.length) {
    var _unary__edvuaz = index;
    index = _unary__edvuaz + 1 | 0;
    var char = charCodeAt(replacement, _unary__edvuaz);
    if (char === _Char___init__impl__6a9atx(92)) {
      if (index === replacement.length)
        throw IllegalArgumentException.o('The Char to be escaped is missing');
      var _unary__edvuaz_0 = index;
      index = _unary__edvuaz_0 + 1 | 0;
      result.k7(charCodeAt(replacement, _unary__edvuaz_0));
    } else if (char === _Char___init__impl__6a9atx(36)) {
      if (index === replacement.length)
        throw IllegalArgumentException.o('Capturing group index is missing');
      if (charCodeAt(replacement, index) === _Char___init__impl__6a9atx(123)) {
        index = index + 1 | 0;
        var endIndex = readGroupName(replacement, index);
        if (index === endIndex)
          throw IllegalArgumentException.o('Named capturing group reference should have a non-empty name');
        if (endIndex === replacement.length || !(charCodeAt(replacement, endIndex) === _Char___init__impl__6a9atx(125)))
          throw IllegalArgumentException.o("Named capturing group reference is missing trailing '}'");
        var groupName = substring(replacement, index, endIndex);
        var tmp0_safe_receiver = get(match.la(), groupName);
        var tmp1_elvis_lhs = tmp0_safe_receiver == null ? null : tmp0_safe_receiver.ma_1;
        result.j7(tmp1_elvis_lhs == null ? '' : tmp1_elvis_lhs);
        index = endIndex + 1 | 0;
      } else {
        var containsArg = charCodeAt(replacement, index);
        if (!(_Char___init__impl__6a9atx(48) <= containsArg ? containsArg <= _Char___init__impl__6a9atx(57) : false))
          throw IllegalArgumentException.o('Invalid capturing group reference');
        var groups = match.la();
        var endIndex_0 = readGroupIndex(replacement, index, groups.z());
        var groupIndex = toInt(substring(replacement, index, endIndex_0));
        if (groupIndex >= groups.z())
          throw IndexOutOfBoundsException.k8('Group with index ' + groupIndex + ' does not exist');
        var tmp2_safe_receiver = groups.b1(groupIndex);
        var tmp3_elvis_lhs = tmp2_safe_receiver == null ? null : tmp2_safe_receiver.ma_1;
        result.j7(tmp3_elvis_lhs == null ? '' : tmp3_elvis_lhs);
        index = endIndex_0;
      }
    } else {
      result.k7(char);
    }
  }
  return result.toString();
}
function readGroupName(_this__u8e3s4, startIndex) {
  var index = startIndex;
  $l$loop: while (index < _this__u8e3s4.length) {
    if (charCodeAt(_this__u8e3s4, index) === _Char___init__impl__6a9atx(125)) {
      break $l$loop;
    } else {
      index = index + 1 | 0;
    }
  }
  return index;
}
function get(_this__u8e3s4, name) {
  var tmp0_elvis_lhs = isInterface(_this__u8e3s4, MatchNamedGroupCollection) ? _this__u8e3s4 : null;
  var tmp;
  if (tmp0_elvis_lhs == null) {
    throw UnsupportedOperationException.b8('Retrieving groups by name is not supported on this platform.');
  } else {
    tmp = tmp0_elvis_lhs;
  }
  var namedGroups = tmp;
  return namedGroups.na(name);
}
function readGroupIndex(_this__u8e3s4, startIndex, groupCount) {
  var index = startIndex + 1 | 0;
  var groupIndex = Char__minus_impl_a2frrh(charCodeAt(_this__u8e3s4, startIndex), _Char___init__impl__6a9atx(48));
  $l$loop_0: while (true) {
    var tmp;
    if (index < _this__u8e3s4.length) {
      var containsArg = charCodeAt(_this__u8e3s4, index);
      tmp = _Char___init__impl__6a9atx(48) <= containsArg ? containsArg <= _Char___init__impl__6a9atx(57) : false;
    } else {
      tmp = false;
    }
    if (!tmp) {
      break $l$loop_0;
    }
    var newGroupIndex = imul_0(groupIndex, 10) + Char__minus_impl_a2frrh(charCodeAt(_this__u8e3s4, index), _Char___init__impl__6a9atx(48)) | 0;
    if (0 <= newGroupIndex ? newGroupIndex < groupCount : false) {
      groupIndex = newGroupIndex;
      index = index + 1 | 0;
    } else {
      break $l$loop_0;
    }
  }
  return index;
}
function toFlags$lambda(it) {
  return it.ka_1;
}
function findNext$o$groups$o$iterator$lambda(this$0) {
  return (it) => this$0.b1(it);
}
function hasOwnPrototypeProperty($this, o, name) {
  // Inline function 'kotlin.js.unsafeCast' call
  return Object.prototype.hasOwnProperty.call(o, name);
}
function advanceToNextCharacter($this, index) {
  if (index < get_lastIndex_0($this.wa_1)) {
    // Inline function 'kotlin.js.asDynamic' call
    // Inline function 'kotlin.js.unsafeCast' call
    var code1 = $this.wa_1.charCodeAt(index);
    if (55296 <= code1 ? code1 <= 56319 : false) {
      // Inline function 'kotlin.js.asDynamic' call
      // Inline function 'kotlin.js.unsafeCast' call
      var code2 = $this.wa_1.charCodeAt(index + 1 | 0);
      if (56320 <= code2 ? code2 <= 57343 : false) {
        return index + 2 | 0;
      }
    }
  }
  return index + 1 | 0;
}
function RegexOption_IGNORE_CASE_getInstance() {
  static_init();
  return RegexOption_IGNORE_CASE_instance;
}
var STRING_CASE_INSENSITIVE_ORDER;
function substring(_this__u8e3s4, startIndex, endIndex) {
  _init_properties_stringJs_kt__bg7zye();
  // Inline function 'kotlin.js.asDynamic' call
  return _this__u8e3s4.substring(startIndex, endIndex);
}
function substring_0(_this__u8e3s4, startIndex) {
  _init_properties_stringJs_kt__bg7zye();
  // Inline function 'kotlin.js.asDynamic' call
  return _this__u8e3s4.substring(startIndex);
}
function compareTo_0(_this__u8e3s4, other, ignoreCase) {
  ignoreCase = ignoreCase === VOID ? false : ignoreCase;
  _init_properties_stringJs_kt__bg7zye();
  if (ignoreCase) {
    var n1 = _this__u8e3s4.length;
    var n2 = other.length;
    // Inline function 'kotlin.comparisons.minOf' call
    var min = Math.min(n1, n2);
    if (min === 0)
      return n1 - n2 | 0;
    var inductionVariable = 0;
    if (inductionVariable < min)
      do {
        var index = inductionVariable;
        inductionVariable = inductionVariable + 1 | 0;
        var thisChar = charCodeAt(_this__u8e3s4, index);
        var otherChar = charCodeAt(other, index);
        if (!(thisChar === otherChar)) {
          thisChar = uppercaseChar(thisChar);
          otherChar = uppercaseChar(otherChar);
          if (!(thisChar === otherChar)) {
            // Inline function 'kotlin.text.lowercaseChar' call
            // Inline function 'kotlin.text.lowercase' call
            var this_0 = thisChar;
            // Inline function 'kotlin.js.asDynamic' call
            // Inline function 'kotlin.js.unsafeCast' call
            var tmp$ret$2 = toString(this_0).toLowerCase();
            thisChar = charCodeAt(tmp$ret$2, 0);
            // Inline function 'kotlin.text.lowercaseChar' call
            // Inline function 'kotlin.text.lowercase' call
            var this_1 = otherChar;
            // Inline function 'kotlin.js.asDynamic' call
            // Inline function 'kotlin.js.unsafeCast' call
            var tmp$ret$6 = toString(this_1).toLowerCase();
            otherChar = charCodeAt(tmp$ret$6, 0);
            if (!(thisChar === otherChar)) {
              return Char__compareTo_impl_ypi4mb(thisChar, otherChar);
            }
          }
        }
      }
       while (inductionVariable < min);
    return n1 - n2 | 0;
  } else {
    return compareTo(_this__u8e3s4, other);
  }
}
function concatToString(_this__u8e3s4) {
  _init_properties_stringJs_kt__bg7zye();
  if (_this__u8e3s4.length <= 4096) {
    return String.fromCharCode.apply(null, _this__u8e3s4);
  }
  var result = '';
  var start = 0;
  while (start < _this__u8e3s4.length) {
    var tmp0 = start + 4096 | 0;
    // Inline function 'kotlin.comparisons.minOf' call
    var b = _this__u8e3s4.length;
    var end = Math.min(tmp0, b);
    // Inline function 'kotlin.js.asDynamic' call
    var chunk = _this__u8e3s4.subarray(start, end);
    result = result + String.fromCharCode.apply(null, chunk);
    start = end;
  }
  return result;
}
function toCharArray(_this__u8e3s4) {
  _init_properties_stringJs_kt__bg7zye();
  var tmp = 0;
  var tmp_0 = _this__u8e3s4.length;
  var tmp_1 = charArray(tmp_0);
  while (tmp < tmp_0) {
    var tmp_2 = tmp;
    tmp_1[tmp_2] = charCodeAt(_this__u8e3s4, tmp_2);
    tmp = tmp + 1 | 0;
  }
  return tmp_1;
}
function STRING_CASE_INSENSITIVE_ORDER$lambda(a, b) {
  _init_properties_stringJs_kt__bg7zye();
  return compareTo_0(a, b, true);
}
var properties_initialized_stringJs_kt_nta8o4;
function _init_properties_stringJs_kt__bg7zye() {
  if (!properties_initialized_stringJs_kt_nta8o4) {
    properties_initialized_stringJs_kt_nta8o4 = true;
    var tmp = STRING_CASE_INSENSITIVE_ORDER$lambda;
    STRING_CASE_INSENSITIVE_ORDER = new sam$kotlin_Comparator$0(tmp);
  }
}
function replace(_this__u8e3s4, oldChar, newChar, ignoreCase) {
  ignoreCase = ignoreCase === VOID ? false : ignoreCase;
  var tmp2 = new RegExp(Companion_getInstance_3().o9(toString(oldChar)), ignoreCase ? 'gui' : 'gu');
  // Inline function 'kotlin.text.nativeReplace' call
  var replacement = toString(newChar);
  // Inline function 'kotlin.js.asDynamic' call
  return _this__u8e3s4.replace(tmp2, replacement);
}
function startsWith(_this__u8e3s4, prefix, ignoreCase) {
  ignoreCase = ignoreCase === VOID ? false : ignoreCase;
  if (!ignoreCase) {
    // Inline function 'kotlin.text.nativeStartsWith' call
    // Inline function 'kotlin.js.asDynamic' call
    return _this__u8e3s4.startsWith(prefix, 0);
  } else
    return regionMatches(_this__u8e3s4, 0, prefix, 0, prefix.length, ignoreCase);
}
function repeat(_this__u8e3s4, n) {
  // Inline function 'kotlin.require' call
  if (!(n >= 0)) {
    var message = "Count 'n' must be non-negative, but was " + n + '.';
    throw IllegalArgumentException.o(toString_1(message));
  }
  var tmp;
  switch (n) {
    case 0:
      tmp = '';
      break;
    case 1:
      tmp = toString_1(_this__u8e3s4);
      break;
    default:
      var result = '';
      // Inline function 'kotlin.text.isEmpty' call

      if (!(charSequenceLength(_this__u8e3s4) === 0)) {
        var s = toString_1(_this__u8e3s4);
        var count = n;
        $l$loop: while (true) {
          if ((count & 1) === 1) {
            result = result + s;
          }
          count = count >>> 1 | 0;
          if (count === 0) {
            break $l$loop;
          }
          s = s + s;
        }
      }

      return result;
  }
  return tmp;
}
function equals_0(_this__u8e3s4, other, ignoreCase) {
  ignoreCase = ignoreCase === VOID ? false : ignoreCase;
  if (_this__u8e3s4 == null)
    return other == null;
  if (other == null)
    return false;
  if (!ignoreCase)
    return _this__u8e3s4 == other;
  if (!(_this__u8e3s4.length === other.length))
    return false;
  var inductionVariable = 0;
  var last = _this__u8e3s4.length;
  if (inductionVariable < last)
    do {
      var index = inductionVariable;
      inductionVariable = inductionVariable + 1 | 0;
      var thisChar = charCodeAt(_this__u8e3s4, index);
      var otherChar = charCodeAt(other, index);
      if (!equals_1(thisChar, otherChar, ignoreCase)) {
        return false;
      }
    }
     while (inductionVariable < last);
  return true;
}
function startsWith_0(_this__u8e3s4, prefix, startIndex, ignoreCase) {
  ignoreCase = ignoreCase === VOID ? false : ignoreCase;
  if (!ignoreCase) {
    // Inline function 'kotlin.text.nativeStartsWith' call
    // Inline function 'kotlin.js.asDynamic' call
    return _this__u8e3s4.startsWith(prefix, startIndex);
  } else
    return regionMatches(_this__u8e3s4, startIndex, prefix, 0, prefix.length, ignoreCase);
}
function regionMatches(_this__u8e3s4, thisOffset, other, otherOffset, length, ignoreCase) {
  ignoreCase = ignoreCase === VOID ? false : ignoreCase;
  return regionMatchesImpl(_this__u8e3s4, thisOffset, other, otherOffset, length, ignoreCase);
}
function AbstractCollection$toString$lambda(this$0) {
  return (it) => it === this$0 ? '(this Collection)' : toString_0(it);
}
var Companion_instance_4;
function Companion_getInstance_4() {
  return Companion_instance_4;
}
function toString_3($this, entry) {
  return toString_4($this, entry.m1()) + '=' + toString_4($this, entry.n1());
}
function toString_4($this, o) {
  return o === $this ? '(this Map)' : toString_0(o);
}
function implFindEntry($this, key) {
  var tmp0 = $this.q1();
  var tmp$ret$0;
  $l$block: {
    // Inline function 'kotlin.collections.firstOrNull' call
    var _iterator__ex2g4s = tmp0.w();
    while (_iterator__ex2g4s.x()) {
      var element = _iterator__ex2g4s.y();
      if (equals(element.m1(), key)) {
        tmp$ret$0 = element;
        break $l$block;
      }
    }
    tmp$ret$0 = null;
  }
  return tmp$ret$0;
}
var Companion_instance_5;
function Companion_getInstance_5() {
  return Companion_instance_5;
}
function AbstractMap$toString$lambda(this$0) {
  return (it) => toString_3(this$0, it);
}
var Companion_instance_6;
function Companion_getInstance_6() {
  return Companion_instance_6;
}
function throwIndexOverflow() {
  throw ArithmeticException.q8('Index overflow has happened.');
}
function collectionToArrayCommonImpl(collection) {
  if (collection.e1()) {
    // Inline function 'kotlin.emptyArray' call
    return [];
  }
  // Inline function 'kotlin.arrayOfNulls' call
  var size = collection.z();
  var destination = Array(size);
  var iterator = collection.w();
  var index = 0;
  while (iterator.x()) {
    var _unary__edvuaz = index;
    index = _unary__edvuaz + 1 | 0;
    destination[_unary__edvuaz] = iterator.y();
  }
  return destination;
}
function emptyList() {
  return EmptyList_getInstance();
}
function listOfNotNull(elements) {
  return filterNotNull(elements);
}
function listOf_0(elements) {
  return elements.length > 0 ? asList(elements) : emptyList();
}
function listOfNotNull_0(element) {
  return !(element == null) ? listOf(element) : emptyList();
}
function optimizeReadOnlyList(_this__u8e3s4) {
  switch (_this__u8e3s4.z()) {
    case 0:
      return emptyList();
    case 1:
      return listOf(_this__u8e3s4.b1(0));
    default:
      return _this__u8e3s4;
  }
}
function get_indices(_this__u8e3s4) {
  return numberRangeToNumber(0, _this__u8e3s4.z() - 1 | 0);
}
var EmptyIterator_instance;
function EmptyIterator_getInstance() {
  return EmptyIterator_instance;
}
var EmptyList_instance;
function EmptyList_getInstance() {
  if (EmptyList_instance === VOID)
    new EmptyList();
  return EmptyList_instance;
}
function throwCountOverflow() {
  throw ArithmeticException.q8('Count overflow has happened.');
}
function collectionSizeOrDefault(_this__u8e3s4, default_0) {
  var tmp;
  if (isInterface(_this__u8e3s4, Collection)) {
    tmp = _this__u8e3s4.z();
  } else {
    tmp = default_0;
  }
  return tmp;
}
function getOrImplicitDefault(_this__u8e3s4, key) {
  if (isInterface(_this__u8e3s4, MapWithDefault))
    return _this__u8e3s4.nb(key);
  var tmp$ret$0;
  $l$block_0: {
    // Inline function 'kotlin.collections.getOrElseIfMissing' call
    var value = _this__u8e3s4.p1(key);
    if (value == null && !_this__u8e3s4.o1(key)) {
      throw NoSuchElementException.k('Key ' + toString_0(key) + ' is missing in the map.');
    } else {
      tmp$ret$0 = value;
      break $l$block_0;
    }
  }
  return tmp$ret$0;
}
function mapOf_0(pairs) {
  return pairs.length > 0 ? toMap(pairs, LinkedHashMap.y7(mapCapacity(pairs.length))) : emptyMap();
}
function getValue(_this__u8e3s4, key) {
  return getOrImplicitDefault(_this__u8e3s4, key);
}
function toMap(_this__u8e3s4, destination) {
  // Inline function 'kotlin.apply' call
  putAll(destination, _this__u8e3s4);
  return destination;
}
function emptyMap() {
  var tmp = EmptyMap_getInstance();
  return isInterface(tmp, KtMap) ? tmp : THROW_CCE();
}
function putAll(_this__u8e3s4, pairs) {
  var inductionVariable = 0;
  var last = pairs.length;
  while (inductionVariable < last) {
    var _destruct__k2r9zo = pairs[inductionVariable];
    inductionVariable = inductionVariable + 1 | 0;
    var key = _destruct__k2r9zo.qb();
    var value = _destruct__k2r9zo.rb();
    _this__u8e3s4.b4(key, value);
  }
}
var EmptyMap_instance;
function EmptyMap_getInstance() {
  if (EmptyMap_instance === VOID)
    new EmptyMap();
  return EmptyMap_instance;
}
function hashMapOf(pairs) {
  // Inline function 'kotlin.apply' call
  var this_0 = HashMap.i5(mapCapacity(pairs.length));
  putAll(this_0, pairs);
  return this_0;
}
function addAll(_this__u8e3s4, elements) {
  if (isInterface(elements, Collection))
    return _this__u8e3s4.d1(elements);
  else {
    var result = false;
    var _iterator__ex2g4s = elements.w();
    while (_iterator__ex2g4s.x()) {
      var item = _iterator__ex2g4s.y();
      if (_this__u8e3s4.v(item))
        result = true;
    }
    return result;
  }
}
function generateSequence(seedFunction, nextFunction) {
  return new GeneratorSequence(seedFunction, nextFunction);
}
function calcNext($this) {
  while ($this.ac_1.x()) {
    var item = $this.ac_1.y();
    if ($this.dc_1.gc_1(item) === $this.dc_1.fc_1) {
      $this.cc_1 = item;
      $this.bc_1 = 1;
      return Unit_instance;
    }
  }
  $this.bc_1 = 0;
}
function calcNext_0($this) {
  $this.hc_1 = $this.ic_1 === -2 ? $this.jc_1.kc_1() : $this.jc_1.lc_1(ensureNotNull($this.hc_1));
  $this.ic_1 = $this.hc_1 == null ? 0 : 1;
}
function setOf_0(elements) {
  return toSet(elements);
}
function emptySet() {
  return EmptySet_getInstance();
}
var EmptySet_instance;
function EmptySet_getInstance() {
  if (EmptySet_instance === VOID)
    new EmptySet();
  return EmptySet_instance;
}
function hashSetOf(elements) {
  return toCollection(elements, HashSet.a6(mapCapacity(elements.length)));
}
function optimizeReadOnlySet(_this__u8e3s4) {
  switch (_this__u8e3s4.z()) {
    case 0:
      return emptySet();
    case 1:
      return setOf(_this__u8e3s4.w().y());
    default:
      return _this__u8e3s4;
  }
}
function compareValues(a, b) {
  if (a == null)
    return b == null ? 0 : -1;
  if (b == null)
    return 1;
  return compareTo((!(a == null) ? isComparable(a) : false) ? a : THROW_CCE(), b);
}
function naturalOrder() {
  var tmp = NaturalOrderComparator_instance;
  return isInterface(tmp, Comparator) ? tmp : THROW_CCE();
}
var NaturalOrderComparator_instance;
function NaturalOrderComparator_getInstance() {
  return NaturalOrderComparator_instance;
}
function getProgressionLastElement(start, end, step) {
  var tmp;
  if (step > 0) {
    tmp = start >= end ? end : end - differenceModulo(end, start, step) | 0;
  } else if (step < 0) {
    tmp = start <= end ? end : end + differenceModulo(start, end, -step | 0) | 0;
  } else {
    throw IllegalArgumentException.o('Step is zero.');
  }
  return tmp;
}
function differenceModulo(a, b, c) {
  return mod(mod(a, c) - mod(b, c) | 0, c);
}
function mod(a, b) {
  var mod = a % b | 0;
  return mod >= 0 ? mod : mod + b | 0;
}
var Companion_instance_7;
function Companion_getInstance_7() {
  if (Companion_instance_7 === VOID) {
    Companion_instance_8;
    new Companion_7();
  }
  return Companion_instance_7;
}
var Companion_instance_8;
function Companion_getInstance_8() {
  return Companion_instance_8;
}
function appendElement(_this__u8e3s4, element, transform) {
  if (!(transform == null))
    _this__u8e3s4.g(transform(element));
  else {
    if (element == null ? true : isCharSequence(element))
      _this__u8e3s4.g(element);
    else {
      if (element instanceof Char)
        _this__u8e3s4.k7(element.xc_1);
      else {
        _this__u8e3s4.g(toString_1(element));
      }
    }
  }
}
function equals_1(_this__u8e3s4, other, ignoreCase) {
  ignoreCase = ignoreCase === VOID ? false : ignoreCase;
  if (_this__u8e3s4 === other)
    return true;
  if (!ignoreCase)
    return false;
  var thisUpper = uppercaseChar(_this__u8e3s4);
  var otherUpper = uppercaseChar(other);
  var tmp;
  if (thisUpper === otherUpper) {
    tmp = true;
  } else {
    // Inline function 'kotlin.text.lowercaseChar' call
    // Inline function 'kotlin.text.lowercase' call
    // Inline function 'kotlin.js.asDynamic' call
    // Inline function 'kotlin.js.unsafeCast' call
    var tmp$ret$1 = toString(thisUpper).toLowerCase();
    var tmp_0 = charCodeAt(tmp$ret$1, 0);
    // Inline function 'kotlin.text.lowercaseChar' call
    // Inline function 'kotlin.text.lowercase' call
    // Inline function 'kotlin.js.asDynamic' call
    // Inline function 'kotlin.js.unsafeCast' call
    var tmp$ret$5 = toString(otherUpper).toLowerCase();
    tmp = tmp_0 === charCodeAt(tmp$ret$5, 0);
  }
  return tmp;
}
function toIntOrNull(_this__u8e3s4) {
  return toIntOrNull_0(_this__u8e3s4, 10);
}
function toIntOrNull_0(_this__u8e3s4, radix) {
  checkRadix(radix);
  var length = _this__u8e3s4.length;
  if (length === 0)
    return null;
  var start;
  var isNegative;
  var limit;
  var firstChar = charCodeAt(_this__u8e3s4, 0);
  if (Char__compareTo_impl_ypi4mb(firstChar, _Char___init__impl__6a9atx(48)) < 0) {
    if (length === 1)
      return null;
    start = 1;
    if (firstChar === _Char___init__impl__6a9atx(45)) {
      isNegative = true;
      limit = -2147483648;
    } else if (firstChar === _Char___init__impl__6a9atx(43)) {
      isNegative = false;
      limit = -2147483647;
    } else
      return null;
  } else {
    start = 0;
    isNegative = false;
    limit = -2147483647;
  }
  var limitForMaxRadix = -59652323;
  var limitBeforeMul = limitForMaxRadix;
  var result = 0;
  var inductionVariable = start;
  if (inductionVariable < length)
    do {
      var i = inductionVariable;
      inductionVariable = inductionVariable + 1 | 0;
      var digit = digitOf(charCodeAt(_this__u8e3s4, i), radix);
      if (digit < 0)
        return null;
      if (result < limitBeforeMul) {
        if (limitBeforeMul === limitForMaxRadix) {
          limitBeforeMul = limit / radix | 0;
          if (result < limitBeforeMul) {
            return null;
          }
        } else {
          return null;
        }
      }
      result = imul_0(result, radix);
      if (result < (limit + digit | 0))
        return null;
      result = result - digit | 0;
    }
     while (inductionVariable < length);
  return isNegative ? result : -result | 0;
}
function numberFormatError(input) {
  throw NumberFormatException.w8("Invalid number format: '" + input + "'");
}
function contains_0(_this__u8e3s4, other, ignoreCase) {
  ignoreCase = ignoreCase === VOID ? false : ignoreCase;
  var tmp;
  if (typeof other === 'string') {
    tmp = indexOf_1(_this__u8e3s4, other, VOID, ignoreCase) >= 0;
  } else {
    tmp = indexOf_2(_this__u8e3s4, other, 0, charSequenceLength(_this__u8e3s4), ignoreCase) >= 0;
  }
  return tmp;
}
function padStart(_this__u8e3s4, length, padChar) {
  padChar = padChar === VOID ? _Char___init__impl__6a9atx(32) : padChar;
  return toString_1(padStart_0(isCharSequence(_this__u8e3s4) ? _this__u8e3s4 : THROW_CCE(), length, padChar));
}
function removePrefix(_this__u8e3s4, prefix) {
  if (startsWith_2(_this__u8e3s4, prefix)) {
    return substring_0(_this__u8e3s4, charSequenceLength(prefix));
  }
  return _this__u8e3s4;
}
function trimEnd(_this__u8e3s4, chars) {
  // Inline function 'kotlin.text.trimEnd' call
  var tmp0 = isCharSequence(_this__u8e3s4) ? _this__u8e3s4 : THROW_CCE();
  var tmp$ret$1;
  $l$block: {
    // Inline function 'kotlin.text.trimEnd' call
    var inductionVariable = charSequenceLength(tmp0) - 1 | 0;
    if (0 <= inductionVariable)
      do {
        var index = inductionVariable;
        inductionVariable = inductionVariable + -1 | 0;
        var it = charSequenceGet(tmp0, index);
        if (!contains(chars, it)) {
          tmp$ret$1 = charSequenceSubSequence(tmp0, 0, index + 1 | 0);
          break $l$block;
        }
      }
       while (0 <= inductionVariable);
    tmp$ret$1 = '';
  }
  return toString_1(tmp$ret$1);
}
function contains_1(_this__u8e3s4, char, ignoreCase) {
  ignoreCase = ignoreCase === VOID ? false : ignoreCase;
  return indexOf_3(_this__u8e3s4, char, VOID, ignoreCase) >= 0;
}
function startsWith_1(_this__u8e3s4, char, ignoreCase) {
  ignoreCase = ignoreCase === VOID ? false : ignoreCase;
  return charSequenceLength(_this__u8e3s4) > 0 && equals_1(charSequenceGet(_this__u8e3s4, 0), char, ignoreCase);
}
function endsWith(_this__u8e3s4, char, ignoreCase) {
  ignoreCase = ignoreCase === VOID ? false : ignoreCase;
  return charSequenceLength(_this__u8e3s4) > 0 && equals_1(charSequenceGet(_this__u8e3s4, get_lastIndex_0(_this__u8e3s4)), char, ignoreCase);
}
function trimStart(_this__u8e3s4, chars) {
  // Inline function 'kotlin.text.trimStart' call
  var tmp0 = isCharSequence(_this__u8e3s4) ? _this__u8e3s4 : THROW_CCE();
  var tmp$ret$1;
  $l$block: {
    // Inline function 'kotlin.text.trimStart' call
    var inductionVariable = 0;
    var last = charSequenceLength(tmp0) - 1 | 0;
    if (inductionVariable <= last)
      do {
        var index = inductionVariable;
        inductionVariable = inductionVariable + 1 | 0;
        var it = charSequenceGet(tmp0, index);
        if (!contains(chars, it)) {
          tmp$ret$1 = charSequenceSubSequence(tmp0, index, charSequenceLength(tmp0));
          break $l$block;
        }
      }
       while (inductionVariable <= last);
    tmp$ret$1 = '';
  }
  return toString_1(tmp$ret$1);
}
function get_lastIndex_0(_this__u8e3s4) {
  return charSequenceLength(_this__u8e3s4) - 1 | 0;
}
function isBlank(_this__u8e3s4) {
  var tmp$ret$0;
  $l$block: {
    // Inline function 'kotlin.text.all' call
    var inductionVariable = 0;
    while (inductionVariable < charSequenceLength(_this__u8e3s4)) {
      var element = charSequenceGet(_this__u8e3s4, inductionVariable);
      inductionVariable = inductionVariable + 1 | 0;
      if (!isWhitespace(element)) {
        tmp$ret$0 = false;
        break $l$block;
      }
    }
    tmp$ret$0 = true;
  }
  return tmp$ret$0;
}
function trim(_this__u8e3s4) {
  // Inline function 'kotlin.text.trim' call
  var startIndex = 0;
  var endIndex = charSequenceLength(_this__u8e3s4) - 1 | 0;
  var startFound = false;
  $l$loop: while (startIndex <= endIndex) {
    var index = !startFound ? startIndex : endIndex;
    var p0 = charSequenceGet(_this__u8e3s4, index);
    var match = isWhitespace(p0);
    if (!startFound) {
      if (!match)
        startFound = true;
      else
        startIndex = startIndex + 1 | 0;
    } else {
      if (!match)
        break $l$loop;
      else
        endIndex = endIndex - 1 | 0;
    }
  }
  return charSequenceSubSequence(_this__u8e3s4, startIndex, endIndex + 1 | 0);
}
function indexOf_1(_this__u8e3s4, string, startIndex, ignoreCase) {
  startIndex = startIndex === VOID ? 0 : startIndex;
  ignoreCase = ignoreCase === VOID ? false : ignoreCase;
  var tmp;
  var tmp_0;
  if (ignoreCase) {
    tmp_0 = true;
  } else {
    tmp_0 = !(typeof _this__u8e3s4 === 'string');
  }
  if (tmp_0) {
    tmp = indexOf_2(_this__u8e3s4, string, startIndex, charSequenceLength(_this__u8e3s4), ignoreCase);
  } else {
    // Inline function 'kotlin.text.nativeIndexOf' call
    // Inline function 'kotlin.js.asDynamic' call
    tmp = _this__u8e3s4.indexOf(string, startIndex);
  }
  return tmp;
}
function indexOf_2(_this__u8e3s4, other, startIndex, endIndex, ignoreCase, last) {
  last = last === VOID ? false : last;
  var indices = !last ? numberRangeToNumber(coerceAtLeast(startIndex, 0), coerceAtMost(endIndex, charSequenceLength(_this__u8e3s4))) : downTo(coerceAtMost(startIndex, get_lastIndex_0(_this__u8e3s4)), coerceAtLeast(endIndex, 0));
  var tmp;
  if (typeof _this__u8e3s4 === 'string') {
    tmp = typeof other === 'string';
  } else {
    tmp = false;
  }
  if (tmp) {
    var inductionVariable = indices.qc_1;
    var last_0 = indices.rc_1;
    var step = indices.sc_1;
    if (step > 0 && inductionVariable <= last_0 || (step < 0 && last_0 <= inductionVariable))
      do {
        var index = inductionVariable;
        inductionVariable = inductionVariable + step | 0;
        if (regionMatches(other, 0, _this__u8e3s4, index, other.length, ignoreCase))
          return index;
      }
       while (!(index === last_0));
  } else {
    var inductionVariable_0 = indices.qc_1;
    var last_1 = indices.rc_1;
    var step_0 = indices.sc_1;
    if (step_0 > 0 && inductionVariable_0 <= last_1 || (step_0 < 0 && last_1 <= inductionVariable_0))
      do {
        var index_0 = inductionVariable_0;
        inductionVariable_0 = inductionVariable_0 + step_0 | 0;
        if (regionMatchesImpl(other, 0, _this__u8e3s4, index_0, charSequenceLength(other), ignoreCase))
          return index_0;
      }
       while (!(index_0 === last_1));
  }
  return -1;
}
function removeRange(_this__u8e3s4, range) {
  return removeRange_0(_this__u8e3s4, range.ga(), range.ha() + 1 | 0);
}
function padStart_0(_this__u8e3s4, length, padChar) {
  padChar = padChar === VOID ? _Char___init__impl__6a9atx(32) : padChar;
  if (length < 0)
    throw IllegalArgumentException.o('Desired length ' + length + ' is less than zero.');
  if (length <= charSequenceLength(_this__u8e3s4))
    return charSequenceSubSequence(_this__u8e3s4, 0, charSequenceLength(_this__u8e3s4));
  var sb = StringBuilder.n7(length);
  var inductionVariable = 1;
  var last = length - charSequenceLength(_this__u8e3s4) | 0;
  if (inductionVariable <= last)
    do {
      var i = inductionVariable;
      inductionVariable = inductionVariable + 1 | 0;
      sb.k7(padChar);
    }
     while (!(i === last));
  sb.g(_this__u8e3s4);
  return sb;
}
function startsWith_2(_this__u8e3s4, prefix, ignoreCase) {
  ignoreCase = ignoreCase === VOID ? false : ignoreCase;
  var tmp;
  var tmp_0;
  if (!ignoreCase) {
    tmp_0 = typeof _this__u8e3s4 === 'string';
  } else {
    tmp_0 = false;
  }
  if (tmp_0) {
    tmp = typeof prefix === 'string';
  } else {
    tmp = false;
  }
  if (tmp)
    return startsWith(_this__u8e3s4, prefix);
  else {
    return regionMatchesImpl(_this__u8e3s4, 0, prefix, 0, charSequenceLength(prefix), ignoreCase);
  }
}
function replaceRange(_this__u8e3s4, range, replacement) {
  return replaceRange_0(_this__u8e3s4, range.ga(), range.ha() + 1 | 0, replacement);
}
function indexOf_3(_this__u8e3s4, char, startIndex, ignoreCase) {
  startIndex = startIndex === VOID ? 0 : startIndex;
  ignoreCase = ignoreCase === VOID ? false : ignoreCase;
  var tmp;
  var tmp_0;
  if (ignoreCase) {
    tmp_0 = true;
  } else {
    tmp_0 = !(typeof _this__u8e3s4 === 'string');
  }
  if (tmp_0) {
    // Inline function 'kotlin.charArrayOf' call
    var tmp$ret$0 = charArrayOf([char]);
    tmp = indexOfAny(_this__u8e3s4, tmp$ret$0, startIndex, ignoreCase);
  } else {
    // Inline function 'kotlin.text.nativeIndexOf' call
    // Inline function 'kotlin.text.nativeIndexOf' call
    var str = toString(char);
    // Inline function 'kotlin.js.asDynamic' call
    tmp = _this__u8e3s4.indexOf(str, startIndex);
  }
  return tmp;
}
function regionMatchesImpl(_this__u8e3s4, thisOffset, other, otherOffset, length, ignoreCase) {
  if (otherOffset < 0 || thisOffset < 0 || thisOffset > (charSequenceLength(_this__u8e3s4) - length | 0) || otherOffset > (charSequenceLength(other) - length | 0)) {
    return false;
  }
  var inductionVariable = 0;
  if (inductionVariable < length)
    do {
      var index = inductionVariable;
      inductionVariable = inductionVariable + 1 | 0;
      if (!equals_1(charSequenceGet(_this__u8e3s4, thisOffset + index | 0), charSequenceGet(other, otherOffset + index | 0), ignoreCase))
        return false;
    }
     while (inductionVariable < length);
  return true;
}
function removeRange_0(_this__u8e3s4, startIndex, endIndex) {
  if (endIndex < startIndex)
    throw IndexOutOfBoundsException.k8('End index (' + endIndex + ') is less than start index (' + startIndex + ').');
  if (endIndex === startIndex)
    return charSequenceSubSequence(_this__u8e3s4, 0, charSequenceLength(_this__u8e3s4));
  var sb = StringBuilder.n7(charSequenceLength(_this__u8e3s4) - (endIndex - startIndex | 0) | 0);
  // Inline function 'kotlin.text.appendRange' call
  sb.e9(_this__u8e3s4, 0, startIndex);
  // Inline function 'kotlin.text.appendRange' call
  var endIndex_0 = charSequenceLength(_this__u8e3s4);
  sb.e9(_this__u8e3s4, endIndex, endIndex_0);
  return sb;
}
function replaceRange_0(_this__u8e3s4, startIndex, endIndex, replacement) {
  if (endIndex < startIndex)
    throw IndexOutOfBoundsException.k8('End index (' + endIndex + ') is less than start index (' + startIndex + ').');
  var sb = StringBuilder.f();
  // Inline function 'kotlin.text.appendRange' call
  sb.e9(_this__u8e3s4, 0, startIndex);
  sb.g(replacement);
  // Inline function 'kotlin.text.appendRange' call
  var endIndex_0 = charSequenceLength(_this__u8e3s4);
  sb.e9(_this__u8e3s4, endIndex, endIndex_0);
  return sb;
}
function indexOfAny(_this__u8e3s4, chars, startIndex, ignoreCase) {
  startIndex = startIndex === VOID ? 0 : startIndex;
  ignoreCase = ignoreCase === VOID ? false : ignoreCase;
  var tmp;
  if (!ignoreCase && chars.length === 1) {
    tmp = typeof _this__u8e3s4 === 'string';
  } else {
    tmp = false;
  }
  if (tmp) {
    var char = single(chars);
    // Inline function 'kotlin.text.nativeIndexOf' call
    // Inline function 'kotlin.text.nativeIndexOf' call
    var str = toString(char);
    // Inline function 'kotlin.js.asDynamic' call
    return _this__u8e3s4.indexOf(str, startIndex);
  }
  var inductionVariable = coerceAtLeast(startIndex, 0);
  var last = get_lastIndex_0(_this__u8e3s4);
  if (inductionVariable <= last)
    do {
      var index = inductionVariable;
      inductionVariable = inductionVariable + 1 | 0;
      var charAtIndex = charSequenceGet(_this__u8e3s4, index);
      var tmp$ret$3;
      $l$block: {
        // Inline function 'kotlin.collections.any' call
        var inductionVariable_0 = 0;
        var last_0 = chars.length;
        while (inductionVariable_0 < last_0) {
          var element = chars[inductionVariable_0];
          inductionVariable_0 = inductionVariable_0 + 1 | 0;
          if (equals_1(element, charAtIndex, ignoreCase)) {
            tmp$ret$3 = true;
            break $l$block;
          }
        }
        tmp$ret$3 = false;
      }
      if (tmp$ret$3)
        return index;
    }
     while (!(index === last));
  return -1;
}
var UNINITIALIZED_VALUE_instance;
function UNINITIALIZED_VALUE_getInstance() {
  return UNINITIALIZED_VALUE_instance;
}
function to(_this__u8e3s4, that) {
  return new Pair(_this__u8e3s4, that);
}
function _UShort___init__impl__jigrne(data) {
  return data;
}
function _UShort___get_data__impl__g0245($this) {
  return $this;
}
function capTags(tags) {
  // Inline function 'kotlin.collections.distinctBy' call
  var set = HashSet.w5();
  var list = ArrayList.u();
  var _iterator__ex2g4s = tags.w();
  while (_iterator__ex2g4s.x()) {
    var e = _iterator__ex2g4s.y();
    // Inline function 'kotlin.text.lowercase' call
    // Inline function 'kotlin.js.asDynamic' call
    var key = e.toLowerCase();
    if (set.v(key)) {
      list.v(e);
    }
  }
  return take(list, 3);
}
function get_dayMonth() {
  _init_properties_AddCalendar_kt__uswsab();
  return dayMonth;
}
var dayMonth;
function get_spaces() {
  _init_properties_AddCalendar_kt__uswsab();
  return spaces;
}
var spaces;
function get_nextWord() {
  _init_properties_AddCalendar_kt__uswsab();
  return nextWord;
}
var nextWord;
var properties_initialized_AddCalendar_kt_dt89jj;
function _init_properties_AddCalendar_kt__uswsab() {
  if (!properties_initialized_AddCalendar_kt_dt89jj) {
    properties_initialized_AddCalendar_kt_dt89jj = true;
    dayMonth = Regex.s9('(\\d{1,2})/(\\d{1,2})(?:/(\\d{4}))?');
    spaces = Regex.s9('\\s+');
    nextWord = Regex.s9('^next\\s+|^(?:il\\s+|la\\s+)?prossim[oa]\\s+|\\s+prossim[oa]$');
  }
}
var static_init_called_0;
function static_init_0() {
  if (static_init_called_0)
    return Unit_instance;
  static_init_called_0 = true;
  DayPart_Morning_instance = new DayPart('Morning', 0);
  DayPart_Afternoon_instance = new DayPart('Afternoon', 1);
  DayPart_Evening_instance = new DayPart('Evening', 2);
}
var DayPart_Morning_instance;
var DayPart_Afternoon_instance;
var DayPart_Evening_instance;
function DayPart_Morning_getInstance() {
  static_init_0();
  return DayPart_Morning_instance;
}
function DayPart_Afternoon_getInstance() {
  static_init_0();
  return DayPart_Afternoon_instance;
}
function DayPart_Evening_getInstance() {
  static_init_0();
  return DayPart_Evening_instance;
}
function get_durationRe() {
  _init_properties_Durations_kt__xwjleb();
  return durationRe;
}
var durationRe;
var bodyRe;
function minutesOf(m) {
  _init_properties_Durations_kt__xwjleb();
  var _destruct__k2r9zo = m.cb();
  // Inline function 'kotlin.text.Destructured.component1' call
  var hours = _destruct__k2r9zo.yc_1.bb().b1(1);
  // Inline function 'kotlin.text.Destructured.component2' call
  var tight = _destruct__k2r9zo.yc_1.bb().b1(2);
  // Inline function 'kotlin.text.Destructured.component3' call
  var spaced = _destruct__k2r9zo.yc_1.bb().b1(3);
  // Inline function 'kotlin.text.Destructured.component4' call
  var alone = _destruct__k2r9zo.yc_1.bb().b1(4);
  var tmp;
  // Inline function 'kotlin.text.isNotEmpty' call
  if (charSequenceLength(alone) > 0) {
    tmp = toInt(alone);
  } else {
    var h = toDouble(replace(hours, _Char___init__impl__6a9atx(44), _Char___init__impl__6a9atx(46)));
    // Inline function 'kotlin.text.ifEmpty' call
    var tmp_0;
    // Inline function 'kotlin.text.isEmpty' call
    if (charSequenceLength(tight) === 0) {
      tmp_0 = spaced;
    } else {
      tmp_0 = tight;
    }
    var tmp$ret$5 = tmp_0;
    var tmp0_elvis_lhs = toIntOrNull(tmp$ret$5);
    var extra = tmp0_elvis_lhs == null ? 0 : tmp0_elvis_lhs;
    if (extra >= 60 || (extra > 0 && !(h % 1.0 === 0.0)))
      return null;
    tmp = roundToInt(h * 60) + extra | 0;
  }
  var minutes = tmp;
  // Inline function 'kotlin.takeIf' call
  var tmp_1;
  if (1 <= minutes ? minutes <= 1440 : false) {
    tmp_1 = minutes;
  } else {
    tmp_1 = null;
  }
  return tmp_1;
}
function findDuration(text) {
  _init_properties_Durations_kt__xwjleb();
  var tmp0 = get_durationRe().x9(text);
  var tmp$ret$0;
  $l$block: {
    // Inline function 'kotlin.sequences.firstNotNullOfOrNull' call
    var _iterator__ex2g4s = tmp0.w();
    while (_iterator__ex2g4s.x()) {
      var element = _iterator__ex2g4s.y();
      var tmp0_safe_receiver = minutesOf(element);
      var tmp;
      if (tmp0_safe_receiver == null) {
        tmp = null;
      } else {
        // Inline function 'kotlin.let' call
        tmp = to(tmp0_safe_receiver, element.ca());
      }
      var result = tmp;
      if (!(result == null)) {
        tmp$ret$0 = result;
        break $l$block;
      }
    }
    tmp$ret$0 = null;
  }
  return tmp$ret$0;
}
function durationToken(m) {
  _init_properties_Durations_kt__xwjleb();
  return m < 60 ? '' + m + 'm' : (m % 60 | 0) === 0 ? '' + (m / 60 | 0) + 'h' : '' + (m / 60 | 0) + 'h' + padStart((m % 60 | 0).toString(), 2, _Char___init__impl__6a9atx(48));
}
var properties_initialized_Durations_kt_1lqpht;
function _init_properties_Durations_kt__xwjleb() {
  if (!properties_initialized_Durations_kt_1lqpht) {
    properties_initialized_Durations_kt_1lqpht = true;
    durationRe = Regex.r9('(?<!\\S)~(?:(\\d{1,2}(?:[.,]\\d)?)\\s?(?:hours|hour|hrs|hr|h|ore|ora)(?:(\\d{1,2})(?:min|m)?|\\s(\\d{1,2})\\s?(?:minutes|minute|minuti|min|m))?|(\\d{1,4})\\s?(?:minutes|minute|minuti|mins|min|m))(?![\\p{L}\\p{N}])', RegexOption_IGNORE_CASE_getInstance());
    bodyRe = Regex.r9('(\\d{1,2}(?:[.,]\\d)?)\\s?(?:hours|hour|hrs|hr|h|ore|ora)(?:(\\d{1,2})(?:min|m)?|\\s(\\d{1,2})\\s?(?:minutes|minute|minuti|min|m))?|(\\d{1,4})\\s?(?:minutes|minute|minuti|mins|min|m)', RegexOption_IGNORE_CASE_getInstance());
  }
}
function get_re() {
  _init_properties_ParsedRecurrence_kt__a1xmtd();
  return re;
}
var re;
function get_weekdayRegex() {
  _init_properties_ParsedRecurrence_kt__a1xmtd();
  return weekdayRegex;
}
var weekdayRegex;
function parseRecurrence(text) {
  _init_properties_ParsedRecurrence_kt__a1xmtd();
  var tmp0_elvis_lhs = get_re().v9(text);
  var tmp;
  if (tmp0_elvis_lhs == null) {
    return null;
  } else {
    tmp = tmp0_elvis_lhs;
  }
  var m = tmp;
  // Inline function 'kotlin.text.lowercase' call
  // Inline function 'kotlin.js.asDynamic' call
  // Inline function 'kotlin.text.ifEmpty' call
  var this_0 = m.bb().b1(4).toLowerCase();
  var tmp_0;
  // Inline function 'kotlin.text.isEmpty' call
  if (charSequenceLength(this_0) === 0) {
    // Inline function 'kotlin.text.lowercase' call
    // Inline function 'kotlin.js.asDynamic' call
    tmp_0 = m.n1().toLowerCase();
  } else {
    tmp_0 = this_0;
  }
  var token = tmp_0;
  var tmp1_elvis_lhs = toIntOrNull(m.bb().b1(3));
  var interval = tmp1_elvis_lhs == null ? 1 : tmp1_elvis_lhs;
  var isWeekday = get_weekdayRegex().t9(token);
  var unit = isWeekday || (startsWith(token, 'week') && !(token === 'weekdays') && !(token === 'weekday')) || startsWith(token, 'settiman') ? RepeatUnit_Week_getInstance() : startsWith(token, 'month') || startsWith(token, 'mes') ? RepeatUnit_Month_getInstance() : startsWith(token, 'year') || startsWith(token, 'ann') ? RepeatUnit_Year_getInstance() : setOf_0(['weekday', 'weekdays', 'working day', 'working days']).j1(token) || contains_0(token, 'lavorativ') || contains_0(token, 'ferial') ? RepeatUnit_Weekday_getInstance() : RepeatUnit_Day_getInstance();
  var tmp_1;
  if (unit.equals(RepeatUnit_Weekday_getInstance()) && !(interval === 1)) {
    tmp_1 = true;
  } else {
    var tmp_2;
    if (isWeekday) {
      var tmp_3;
      if (!(interval === 1)) {
        tmp_3 = true;
      } else {
        // Inline function 'kotlin.text.isNotEmpty' call
        var this_1 = m.bb().b1(2);
        tmp_3 = charSequenceLength(this_1) > 0;
      }
      tmp_2 = tmp_3;
    } else {
      tmp_2 = false;
    }
    tmp_1 = tmp_2;
  }
  if (tmp_1)
    return null;
  // Inline function 'kotlin.text.isNotEmpty' call
  var this_2 = m.bb().b1(2);
  var tmp$ret$8 = charSequenceLength(this_2) > 0;
  var tmp_4 = new Recurrence(unit, interval, tmp$ret$8);
  var tmp_5 = m.ca();
  // Inline function 'kotlin.takeIf' call
  var tmp_6;
  if (isWeekday) {
    tmp_6 = token;
  } else {
    tmp_6 = null;
  }
  var tmp$ret$9 = tmp_6;
  return new ParsedRecurrence(tmp_4, tmp_5, tmp$ret$9);
}
var properties_initialized_ParsedRecurrence_kt_5dkfst;
function _init_properties_ParsedRecurrence_kt__a1xmtd() {
  if (!properties_initialized_ParsedRecurrence_kt_5dkfst) {
    properties_initialized_ParsedRecurrence_kt_5dkfst = true;
    re = Regex.r9('(?<![\\p{L}\\p{N}])(?:(every|ogni)(!)?\\s+(?:([1-9]\\d{0,2})\\s+)?(weekdays?|working days?|giorn[oi] lavorativ[oi]|giorn[oi] ferial[ei]|days?|weeks?|months?|years?|giorn[oi]|settiman[ae]|mes[ei]|ann[oi]|mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?|luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica)|daily|weekly|monthly|yearly|quotidianamente|tutti i giorni)(?![\\p{L}\\p{N}])', RegexOption_IGNORE_CASE_getInstance());
    weekdayRegex = Regex.r9('mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?|luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica', RegexOption_IGNORE_CASE_getInstance());
  }
}
function get_AMOUNT_UNIT() {
  _init_properties_Reminders_kt__j0imz3();
  return AMOUNT_UNIT;
}
var AMOUNT_UNIT;
function get_PART_OR_AT() {
  _init_properties_Reminders_kt__j0imz3();
  return PART_OR_AT;
}
var PART_OR_AT;
function get_CLOCK_TIME() {
  _init_properties_Reminders_kt__j0imz3();
  return CLOCK_TIME;
}
var CLOCK_TIME;
function get_DATE_START() {
  _init_properties_Reminders_kt__j0imz3();
  return DATE_START;
}
var DATE_START;
function get_PART_WORD() {
  _init_properties_Reminders_kt__j0imz3();
  return PART_WORD;
}
var PART_WORD;
function get_ITALIAN_TIME_WORD() {
  _init_properties_Reminders_kt__j0imz3();
  return ITALIAN_TIME_WORD;
}
var ITALIAN_TIME_WORD;
function get_MORNING() {
  _init_properties_Reminders_kt__j0imz3();
  return MORNING;
}
var MORNING;
function get_DAY_PARTS() {
  _init_properties_Reminders_kt__j0imz3();
  return DAY_PARTS;
}
var DAY_PARTS;
function parseReminder(expr, now, calendar) {
  _init_properties_Reminders_kt__j0imz3();
  // Inline function 'kotlin.text.trim' call
  // Inline function 'kotlin.text.lowercase' call
  // Inline function 'kotlin.js.asDynamic' call
  var e = toString_1(trim(isCharSequence(expr) ? expr : THROW_CCE())).toLowerCase();
  var tmp0_safe_receiver = get_AMOUNT_UNIT().y9(e);
  if (tmp0_safe_receiver == null)
    null;
  else {
    // Inline function 'kotlin.let' call
    var unit;
    switch (tmp0_safe_receiver.bb().b1(2)) {
      case 'h':
        unit = 60;
        break;
      case 'd':
        unit = 1440;
        break;
      default:
        unit = 1;
        break;
    }
    var tmp1_elvis_lhs = toIntOrNull(tmp0_safe_receiver.bb().b1(1));
    var tmp;
    if (tmp1_elvis_lhs == null) {
      return null;
    } else {
      tmp = tmp1_elvis_lhs;
    }
    var amount = tmp;
    if (amount > (2147483647 / unit | 0))
      return null;
    return new Before(imul_0(amount, unit));
  }
  var today = dayOfMoment(now);
  var tmp1_safe_receiver = get_DATE_START().v9(e);
  var dateWord = tmp1_safe_receiver == null ? null : tmp1_safe_receiver.n1();
  if (!(dateWord == null) && !calendar.gd(dateWord))
    return null;
  // Inline function 'kotlin.text.orEmpty' call
  var tmp$ret$5 = dateWord == null ? '' : dateWord;
  var rest = removePrefix(e, tmp$ret$5);
  var tmp2_safe_receiver = get_PART_WORD().v9(rest);
  var part = tmp2_safe_receiver == null ? null : tmp2_safe_receiver.n1();
  var italian = get_ITALIAN_TIME_WORD().u9(rest);
  // Inline function 'kotlin.text.replace' call
  // Inline function 'kotlin.text.trim' call
  var this_0 = get_PART_OR_AT().aa(rest, '');
  var left = toString_1(trim(isCharSequence(this_0) ? this_0 : THROW_CCE()));
  var tmp_0;
  // Inline function 'kotlin.text.isEmpty' call
  if (charSequenceLength(left) === 0) {
    tmp_0 = null;
  } else {
    var tmp3_elvis_lhs = get_CLOCK_TIME().y9(left);
    var tmp_1;
    if (tmp3_elvis_lhs == null) {
      return null;
    } else {
      tmp_1 = tmp3_elvis_lhs;
    }
    // Inline function 'kotlin.let' call
    var m = tmp_1;
    var h = toInt(m.bb().b1(1));
    // Inline function 'kotlin.text.ifEmpty' call
    var this_1 = m.bb().b1(2);
    var tmp_2;
    // Inline function 'kotlin.text.isEmpty' call
    if (charSequenceLength(this_1) === 0) {
      tmp_2 = '0';
    } else {
      tmp_2 = this_1;
    }
    var tmp$ret$11 = tmp_2;
    var min = toInt(tmp$ret$11);
    var tmp_3;
    // Inline function 'kotlin.text.isNotEmpty' call
    var this_2 = m.bb().b1(3);
    if (charSequenceLength(this_2) > 0) {
      tmp_3 = !(1 <= h ? h <= 12 : false);
    } else {
      tmp_3 = false;
    }
    if (tmp_3)
      return null;
    if (m.bb().b1(3) === 'pm') {
      if (h < 12)
        h = h + 12 | 0;
    } else {
      if (m.bb().b1(3) === 'am') {
        if (h === 12)
          h = 0;
      } else {
        if (!(part == null) && !setOf_0(['morning', 'mattina']).j1(part) && h < 12)
          h = h + 12 | 0;
        else {
          var tmp_4;
          var tmp_5;
          if (italian && part == null) {
            // Inline function 'kotlin.text.isEmpty' call
            var this_3 = m.bb().b1(2);
            tmp_5 = charSequenceLength(this_3) === 0;
          } else {
            tmp_5 = false;
          }
          if (tmp_5) {
            tmp_4 = 1 <= h ? h <= 6 : false;
          } else {
            tmp_4 = false;
          }
          if (tmp_4)
            h = h + 12 | 0;
        }
      }
    }
    if (h > 23 || min > 59)
      return null;
    tmp_0 = timeOfDay(h, min);
  }
  var time = tmp_0;
  if (dateWord == null && part == null && time == null)
    return null;
  var tmp_6;
  if (time == null) {
    var tmp_7;
    if (part == null) {
      tmp_7 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_7 = get_DAY_PARTS().p1(part);
    }
    tmp_6 = tmp_7;
  } else {
    tmp_6 = time;
  }
  var tmp6_elvis_lhs = tmp_6;
  var tmp_8;
  if (tmp6_elvis_lhs == null) {
    switch (dateWord) {
      case 'tonight':
      case 'stanotte':
        tmp_8 = getValue(get_DAY_PARTS(), 'night');
        break;
      case 'stasera':
        tmp_8 = getValue(get_DAY_PARTS(), 'evening');
        break;
      default:
        tmp_8 = get_MORNING();
        break;
    }
  } else {
    tmp_8 = tmp6_elvis_lhs;
  }
  var at = tmp_8;
  if (dateWord == null) {
    var first = today * 1440.0 + at;
    return new At(first > now ? first : first + 1440);
  }
  var moment = (today + calendar.id(dateWord, today) | 0) * 1440.0 + at;
  var weekday = setOf_0(['mon', 'tue', 'wed', 'thu', 'fri', 'sat', 'sun', 'lun', 'mar', 'mer', 'gio', 'ven', 'sab', 'dom']).j1(take_0(dateWord, 3));
  if (weekday && moment <= now)
    moment = moment + 10080;
  return new At(moment);
}
function durationLabel(minutes) {
  _init_properties_Reminders_kt__j0imz3();
  var tmp;
  if ((minutes % 1440 | 0) === 0) {
    // Inline function 'kotlin.let' call
    var it = minutes / 1440 | 0;
    tmp = '' + it + ' ' + (it === 1 ? 'day' : 'days');
  } else if (minutes >= 60) {
    tmp = '' + (minutes / 60 | 0) + ' h' + (!((minutes % 60 | 0) === 0) ? ' ' + (minutes % 60 | 0) + ' min' : '');
  } else {
    tmp = '' + minutes + ' min';
  }
  return tmp;
}
function timeOfDay(h, min) {
  _init_properties_Reminders_kt__j0imz3();
  return imul_0(h, 60) + min | 0;
}
function dayOfMoment(now) {
  _init_properties_Reminders_kt__j0imz3();
  // Inline function 'kotlin.math.floor' call
  var x = now / 1440;
  var tmp$ret$0 = Math.floor(x);
  return numberToInt(tmp$ret$0);
}
function reminderLabel(r, today, calendar) {
  _init_properties_Reminders_kt__j0imz3();
  var tmp;
  if (r instanceof At) {
    var date = dayOfMoment(r.xd_1);
    var day;
    switch (date - today | 0) {
      case 0:
        day = 'Today';
        break;
      case 1:
        day = 'Tomorrow';
        break;
      default:
        day = calendar.ed_1(date);
        break;
    }
    tmp = day + ', ' + formatTime(hhmm(numberToInt(r.xd_1 - date * 1440.0)));
  } else {
    if (r instanceof Before) {
      tmp = r.wd_1 === 0 ? 'At its time' : durationLabel(r.wd_1) + ' before';
    } else {
      noWhenBranchMatchedException();
    }
  }
  return tmp;
}
var properties_initialized_Reminders_kt_x3j6un;
function _init_properties_Reminders_kt__j0imz3() {
  if (!properties_initialized_Reminders_kt_x3j6un) {
    properties_initialized_Reminders_kt_x3j6un = true;
    AMOUNT_UNIT = Regex.s9('(\\d+)\\s?(min|m|h|d)');
    PART_OR_AT = Regex.s9('\\b(morning|afternoon|evening|night|mattina|pomeriggio|sera|notte|at|alle|ore)\\b');
    CLOCK_TIME = Regex.s9('(\\d{1,2})(?:[:.](\\d{2}))?\\s?(am|pm)?');
    DATE_START = Regex.s9('^(?:today|tonight|tomorrow|next week|next\\s+(?:mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?)|(?:il\\s+|la\\s+)?prossim[oa]\\s+(?:luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica)|(?:luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica)\\s+prossim[oa]|mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?|oggi|stasera|stanotte|dopodomani|domani|(?:la\\s+)?prossima\\s+settimana|settimana\\s+prossima|luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica|(?<![\\p{N}/])\\d{1,2}/\\d{1,2}(?:/\\d{4})?(?![\\p{N}/]))');
    PART_WORD = Regex.s9('\\b(morning|afternoon|evening|night|mattina|pomeriggio|sera|notte)\\b');
    ITALIAN_TIME_WORD = Regex.s9('\\b(alle|ore)\\b');
    MORNING = timeOfDay(9, 0);
    DAY_PARTS = mapOf_0([to('morning', get_MORNING()), to('afternoon', timeOfDay(15, 0)), to('evening', timeOfDay(19, 0)), to('night', timeOfDay(21, 0)), to('mattina', get_MORNING()), to('pomeriggio', timeOfDay(15, 0)), to('sera', timeOfDay(19, 0)), to('notte', timeOfDay(21, 0))]);
  }
}
var static_init_called_1;
function static_init_1() {
  if (static_init_called_1)
    return Unit_instance;
  static_init_called_1 = true;
  TaskMark_Day_instance = new TaskMark('Day', 0);
  TaskMark_Time_instance = new TaskMark('Time', 1);
  TaskMark_Priority_instance = new TaskMark('Priority', 2);
  TaskMark_Tag_instance = new TaskMark('Tag', 3);
  TaskMark_Project_instance = new TaskMark('Project', 4);
  TaskMark_Person_instance = new TaskMark('Person', 5);
  TaskMark_Duration_instance = new TaskMark('Duration', 6);
  TaskMark_Deadline_instance = new TaskMark('Deadline', 7);
  TaskMark_Reminder_instance = new TaskMark('Reminder', 8);
  TaskMark_Repeat_instance = new TaskMark('Repeat', 9);
  TaskMark_Place_instance = new TaskMark('Place', 10);
}
var TaskMark_Day_instance;
var TaskMark_Time_instance;
var TaskMark_Priority_instance;
var TaskMark_Tag_instance;
var TaskMark_Project_instance;
var TaskMark_Person_instance;
var TaskMark_Duration_instance;
var TaskMark_Deadline_instance;
var TaskMark_Reminder_instance;
var TaskMark_Repeat_instance;
var TaskMark_Place_instance;
function TaskMark_Day_getInstance() {
  static_init_1();
  return TaskMark_Day_instance;
}
function TaskMark_Time_getInstance() {
  static_init_1();
  return TaskMark_Time_instance;
}
function TaskMark_Priority_getInstance() {
  static_init_1();
  return TaskMark_Priority_instance;
}
function TaskMark_Tag_getInstance() {
  static_init_1();
  return TaskMark_Tag_instance;
}
function TaskMark_Project_getInstance() {
  static_init_1();
  return TaskMark_Project_instance;
}
function TaskMark_Person_getInstance() {
  static_init_1();
  return TaskMark_Person_instance;
}
function TaskMark_Duration_getInstance() {
  static_init_1();
  return TaskMark_Duration_instance;
}
function TaskMark_Deadline_getInstance() {
  static_init_1();
  return TaskMark_Deadline_instance;
}
function TaskMark_Reminder_getInstance() {
  static_init_1();
  return TaskMark_Reminder_instance;
}
function TaskMark_Repeat_getInstance() {
  static_init_1();
  return TaskMark_Repeat_instance;
}
function TaskMark_Place_getInstance() {
  static_init_1();
  return TaskMark_Place_instance;
}
function get_HOUR_MINUTES() {
  _init_properties_TaskParse_kt__z1rzyc();
  return HOUR_MINUTES;
}
var HOUR_MINUTES;
function get_TIME_WRITTEN() {
  _init_properties_TaskParse_kt__z1rzyc();
  return TIME_WRITTEN;
}
var TIME_WRITTEN;
function without($this, ranges) {
  var chars = toCharArray($this.yd_1);
  // Inline function 'kotlin.collections.forEach' call
  var _iterator__ex2g4s = filterNotNull_0(ranges).w();
  while (_iterator__ex2g4s.x()) {
    var element = _iterator__ex2g4s.y();
    var _iterator__ex2g4s_0 = element.w();
    while (_iterator__ex2g4s_0.x()) {
      var i = _iterator__ex2g4s_0.y();
      if (0 <= i ? i <= (chars.length - 1 | 0) : false) {
        chars[i] = _Char___init__impl__6a9atx(32);
      }
    }
  }
  var tmp0 = concatToString(chars);
  // Inline function 'kotlin.text.replace' call
  // Inline function 'kotlin.text.trim' call
  var this_0 = Companion_getInstance_9().kh_1.aa(tmp0, ' ');
  return toString_1(trim(isCharSequence(this_0) ? this_0 : THROW_CCE()));
}
function append($this, base, token) {
  var tmp;
  if (token == null) {
    tmp = base;
  } else {
    // Inline function 'kotlin.text.isEmpty' call
    if (charSequenceLength(base) === 0) {
      tmp = token;
    } else {
      tmp = base + ' ' + token;
    }
  }
  return tmp;
}
var Companion_instance_9;
function Companion_getInstance_9() {
  if (Companion_instance_9 === VOID)
    new Companion_9();
  return Companion_instance_9;
}
function TaskParse$validReminders$lambda($now, this$0) {
  return (m) => {
    var tmp0_safe_receiver = parseReminder(m.bb().b1(1), $now, this$0.zd_1);
    var tmp;
    if (tmp0_safe_receiver == null) {
      tmp = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp = to(m, tmp0_safe_receiver);
    }
    return tmp;
  };
}
function TaskParse$knownLoc$lambda(a, b) {
  // Inline function 'kotlin.comparisons.compareValuesBy' call
  var tmp = b.length;
  var tmp$ret$2 = a.length;
  return compareValues(tmp, tmp$ret$2);
}
function TaskParse$knownLoc$lambda_0(it) {
  var tmp = Companion_getInstance_3();
  // Inline function 'kotlin.text.trim' call
  var tmp$ret$0 = toString_1(trim(isCharSequence(it) ? it : THROW_CCE()));
  return tmp.o9(tmp$ret$0);
}
function TaskParse$marks$delegate$lambda(this$0) {
  return () => {
    // Inline function 'kotlin.collections.buildList' call
    // Inline function 'kotlin.collections.buildListInternal' call
    // Inline function 'kotlin.apply' call
    var this_0 = ArrayList.u();
    var tmp0_safe_receiver = this$0.ge_1;
    if (tmp0_safe_receiver == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      this_0.v(to(TaskMark_Repeat_getInstance(), tmp0_safe_receiver.od_1));
    }
    var tmp1_safe_receiver = this$0.zf_1;
    if (tmp1_safe_receiver == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      this_0.v(to(TaskMark_Day_getInstance(), tmp1_safe_receiver));
    }
    var tmp2_safe_receiver = this$0.qe_1;
    if (tmp2_safe_receiver == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      this_0.v(to(TaskMark_Time_getInstance(), tmp2_safe_receiver.ca()));
    }
    var tmp3_safe_receiver = this$0.ag_1;
    if (tmp3_safe_receiver == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      this_0.v(to(TaskMark_Time_getInstance(), tmp3_safe_receiver));
    }
    var tmp4_safe_receiver = this$0.me_1;
    if (tmp4_safe_receiver == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      this_0.v(to(TaskMark_Deadline_getInstance(), tmp4_safe_receiver.ca()));
    }
    // Inline function 'kotlin.collections.forEach' call
    var _iterator__ex2g4s = this$0.ke_1.w();
    while (_iterator__ex2g4s.x()) {
      var element = _iterator__ex2g4s.y();
      this_0.v(to(TaskMark_Reminder_getInstance(), element.ca()));
    }
    var tmp5_safe_receiver = this$0.xe_1;
    if (tmp5_safe_receiver == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      this_0.v(to(TaskMark_Priority_getInstance(), tmp5_safe_receiver.ca()));
    }
    var tmp6_safe_receiver = this$0.ye_1;
    if (tmp6_safe_receiver == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      this_0.v(to(TaskMark_Project_getInstance(), tmp6_safe_receiver.ca()));
    }
    // Inline function 'kotlin.collections.forEach' call
    var _iterator__ex2g4s_0 = this$0.ze_1.w();
    while (_iterator__ex2g4s_0.x()) {
      var element_0 = _iterator__ex2g4s_0.y();
      this_0.v(to(TaskMark_Tag_getInstance(), element_0.ca()));
    }
    var tmp7_safe_receiver = this$0.af_1;
    if (tmp7_safe_receiver == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      this_0.v(to(TaskMark_Person_getInstance(), tmp7_safe_receiver.ca()));
    }
    var tmp8_safe_receiver = this$0.cf_1;
    if (tmp8_safe_receiver == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      this_0.v(to(TaskMark_Place_getInstance(), tmp8_safe_receiver.ca()));
    }
    var tmp9_safe_receiver = this$0.ee_1;
    if (tmp9_safe_receiver == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      this_0.v(to(TaskMark_Duration_getInstance(), tmp9_safe_receiver));
    }
    // Inline function 'kotlin.collections.map' call
    var this_1 = this_0.h4();
    // Inline function 'kotlin.collections.mapTo' call
    var destination = ArrayList.a1(collectionSizeOrDefault(this_1, 10));
    var _iterator__ex2g4s_1 = this_1.w();
    while (_iterator__ex2g4s_1.x()) {
      var item = _iterator__ex2g4s_1.y();
      var mark = item.qb();
      var range = item.rb();
      var tmp$ret$30 = to(mark, trimmedIn(range, this$0.yd_1));
      destination.v(tmp$ret$30);
    }
    // Inline function 'kotlin.collections.filter' call
    // Inline function 'kotlin.collections.filterTo' call
    var destination_0 = ArrayList.u();
    var _iterator__ex2g4s_2 = destination.w();
    while (_iterator__ex2g4s_2.x()) {
      var element_1 = _iterator__ex2g4s_2.y();
      var range_0 = element_1.rb();
      if (!range_0.e1()) {
        destination_0.v(element_1);
      }
    }
    return destination_0;
  };
}
function TaskParse$_get_marks_$ref_t3bun0() {
  return constructCallableReference((p0) => p0.mh(), 1, 0, 0);
}
function dayPartOf(word) {
  _init_properties_TaskParse_kt__z1rzyc();
  var tmp;
  if (word == null) {
    tmp = null;
  } else {
    // Inline function 'kotlin.text.lowercase' call
    // Inline function 'kotlin.js.asDynamic' call
    tmp = word.toLowerCase();
  }
  switch (tmp) {
    case 'morning':
    case 'mattina':
    case 'stamattina':
    case 'stamani':
      return DayPart_Morning_getInstance();
    case 'afternoon':
    case 'pomeriggio':
      return DayPart_Afternoon_getInstance();
    case 'evening':
    case 'sera':
    case 'tonight':
    case 'stasera':
      return DayPart_Evening_getInstance();
    default:
      return null;
  }
}
function italianPart(part) {
  _init_properties_TaskParse_kt__z1rzyc();
  var tmp;
  switch (part.s1_1) {
    case 0:
      tmp = 'mattina';
      break;
    case 1:
      tmp = 'pomeriggio';
      break;
    case 2:
      tmp = 'sera';
      break;
    default:
      noWhenBranchMatchedException();
      break;
  }
  return tmp;
}
function inPart(raw, part) {
  _init_properties_TaskParse_kt__z1rzyc();
  if (part == null || equals(part, DayPart_Morning_getInstance()))
    return raw;
  var tmp0_elvis_lhs = get_HOUR_MINUTES().y9(raw);
  var tmp;
  if (tmp0_elvis_lhs == null) {
    return raw;
  } else {
    tmp = tmp0_elvis_lhs;
  }
  var m = tmp;
  var h = toInt(m.bb().b1(1));
  return (1 <= h ? h <= 11 : false) ? '' + (h + 12 | 0) + ':' + m.bb().b1(2) : raw;
}
function hhmm(t) {
  _init_properties_TaskParse_kt__z1rzyc();
  return '' + (t / 60 | 0) + ':' + padStart((t % 60 | 0).toString(), 2, _Char___init__impl__6a9atx(48));
}
function prioMarks(p) {
  _init_properties_TaskParse_kt__z1rzyc();
  return (1 <= p ? p <= 3 : false) ? repeat('!', 4 - p | 0) : '';
}
function prioLabel(p) {
  _init_properties_TaskParse_kt__z1rzyc();
  return (1 <= p ? p <= 3 : false) ? prioMarks(p) + ' ' + Companion_getInstance_9().tg_1.p1(p) : 'No priority';
}
function cap(_this__u8e3s4) {
  _init_properties_TaskParse_kt__z1rzyc();
  // Inline function 'kotlin.text.replaceFirstChar' call
  var tmp;
  // Inline function 'kotlin.text.isNotEmpty' call
  if (charSequenceLength(_this__u8e3s4) > 0) {
    // Inline function 'kotlin.text.uppercase' call
    var this_0 = charCodeAt(_this__u8e3s4, 0);
    // Inline function 'kotlin.js.asDynamic' call
    // Inline function 'kotlin.js.unsafeCast' call
    var tmp$ret$2 = toString(this_0).toUpperCase();
    tmp = toString_1(tmp$ret$2) + substring_0(_this__u8e3s4, 1);
  } else {
    tmp = _this__u8e3s4;
  }
  return tmp;
}
function trimmedIn(_this__u8e3s4, s) {
  _init_properties_TaskParse_kt__z1rzyc();
  var a = coerceAtLeast(_this__u8e3s4.qc_1, 0);
  var b = coerceAtMost(_this__u8e3s4.rc_1, s.length - 1 | 0);
  while (a <= b && isWhitespace(charCodeAt(s, a))) {
    a = a + 1 | 0;
  }
  while (b >= a && isWhitespace(charCodeAt(s, b))) {
    b = b - 1 | 0;
  }
  return numberRangeToNumber(a, b);
}
function formatTime(raw) {
  _init_properties_TaskParse_kt__z1rzyc();
  var tmp = get_TIME_WRITTEN();
  // Inline function 'kotlin.text.trim' call
  // Inline function 'kotlin.text.lowercase' call
  // Inline function 'kotlin.js.asDynamic' call
  var tmp$ret$1 = toString_1(trim(isCharSequence(raw) ? raw : THROW_CCE())).toLowerCase();
  var tmp0_elvis_lhs = tmp.y9(tmp$ret$1);
  var tmp_0;
  if (tmp0_elvis_lhs == null) {
    return raw;
  } else {
    tmp_0 = tmp0_elvis_lhs;
  }
  var m = tmp_0;
  var h = toInt(m.bb().b1(1));
  // Inline function 'kotlin.text.ifEmpty' call
  var this_0 = m.bb().b1(2);
  var tmp_1;
  // Inline function 'kotlin.text.isEmpty' call
  if (charSequenceLength(this_0) === 0) {
    tmp_1 = '00';
  } else {
    tmp_1 = this_0;
  }
  var min = tmp_1;
  // Inline function 'kotlin.text.ifEmpty' call
  var this_1 = m.bb().b1(3);
  var tmp_2;
  // Inline function 'kotlin.text.isEmpty' call
  if (charSequenceLength(this_1) === 0) {
    tmp_2 = h >= 12 ? 'pm' : 'am';
  } else {
    tmp_2 = this_1;
  }
  var suffix = tmp_2;
  if (h > 12)
    h = h - 12 | 0;
  if (h === 0)
    h = 12;
  var tmp_3 = h;
  // Inline function 'kotlin.text.uppercase' call
  // Inline function 'kotlin.js.asDynamic' call
  return '' + tmp_3 + ':' + min + ' ' + suffix.toUpperCase();
}
function italianTime(hour, minute, part) {
  _init_properties_TaskParse_kt__z1rzyc();
  var tmp;
  if (hour > 23) {
    tmp = true;
  } else {
    tmp = (minute == null ? 0 : minute) > 59;
  }
  if (tmp)
    return null;
  var h = part === 'mattina' ? hour : !(part == null) ? hour < 12 ? hour + 12 | 0 : hour : (1 <= hour ? hour <= 6 : false) ? hour + 12 | 0 : hour;
  var tmp_0 = imul_0(h, 60);
  return hhmm(tmp_0 + (minute == null ? 0 : minute) | 0);
}
var properties_initialized_TaskParse_kt_qrrvj6;
function _init_properties_TaskParse_kt__z1rzyc() {
  if (!properties_initialized_TaskParse_kt_qrrvj6) {
    properties_initialized_TaskParse_kt_qrrvj6 = true;
    HOUR_MINUTES = Regex.s9('(\\d{1,2}):(\\d{2})');
    TIME_WRITTEN = Regex.s9('(\\d{1,2})(?::(\\d{2}))?\\s?(am|pm)?');
  }
}
var static_init_called_2;
function static_init_2() {
  if (static_init_called_2)
    return Unit_instance;
  static_init_called_2 = true;
  AiStatus_Ok_instance = new AiStatus('Ok', 0);
  AiStatus_KeyRejected_instance = new AiStatus('KeyRejected', 1);
  AiStatus_NoCredit_instance = new AiStatus('NoCredit', 2);
  AiStatus_RateLimited_instance = new AiStatus('RateLimited', 3);
  AiStatus_Failed_instance = new AiStatus('Failed', 4);
  if (Companion_instance_10 === VOID) {
    Companion_instance;
    new Companion_10();
  }
}
var AiStatus_Ok_instance;
var AiStatus_KeyRejected_instance;
var AiStatus_NoCredit_instance;
var AiStatus_RateLimited_instance;
var AiStatus_Failed_instance;
var Companion_instance_10;
function Companion_getInstance_10() {
  return Companion_instance_10;
}
function AiStatus_Ok_getInstance() {
  static_init_2();
  return AiStatus_Ok_instance;
}
function AiStatus_KeyRejected_getInstance() {
  static_init_2();
  return AiStatus_KeyRejected_instance;
}
function AiStatus_NoCredit_getInstance() {
  static_init_2();
  return AiStatus_NoCredit_instance;
}
function AiStatus_RateLimited_getInstance() {
  static_init_2();
  return AiStatus_RateLimited_instance;
}
function AiStatus_Failed_getInstance() {
  static_init_2();
  return AiStatus_Failed_instance;
}
function fail($this) {
  throw IllegalArgumentException.o('Not JSON at ' + $this.ei_1);
}
function peek($this) {
  while ($this.ei_1 < $this.di_1.length && contains_1(' \t\r\n', charCodeAt($this.di_1, $this.ei_1))) {
    $this.ei_1 = $this.ei_1 + 1 | 0;
  }
  return $this.ei_1 < $this.di_1.length ? charCodeAt($this.di_1, $this.ei_1) : _Char___init__impl__6a9atx(0);
}
function take_1($this, c) {
  var tmp;
  if (peek($this) === c) {
    var _unary__edvuaz = $this.ei_1;
    $this.ei_1 = _unary__edvuaz + 1 | 0;
    tmp = _unary__edvuaz;
  } else {
    fail($this);
  }
  return tmp;
}
function value_0($this, depth) {
  if (depth > 64) {
    fail($this);
  }
  var tmp0_subject = peek($this);
  var tmp;
  if (tmp0_subject === _Char___init__impl__6a9atx(123)) {
    // Inline function 'kotlin.collections.buildMap' call
    // Inline function 'kotlin.collections.buildMapInternal' call
    // Inline function 'kotlin.apply' call
    var this_0 = LinkedHashMap.x7();
    var tmp_0 = _Char___init__impl__6a9atx(125);
    items($this, tmp_0, Json$Reader$value$lambda($this, this_0, depth));
    tmp = this_0.h4();
  } else if (tmp0_subject === _Char___init__impl__6a9atx(91)) {
    // Inline function 'kotlin.collections.buildList' call
    // Inline function 'kotlin.collections.buildListInternal' call
    // Inline function 'kotlin.apply' call
    var this_1 = ArrayList.u();
    var tmp_1 = _Char___init__impl__6a9atx(93);
    items($this, tmp_1, Json$Reader$value$lambda_0(this_1, $this, depth));
    tmp = this_1.h4();
  } else if (tmp0_subject === _Char___init__impl__6a9atx(34)) {
    tmp = string($this);
  } else if (tmp0_subject === _Char___init__impl__6a9atx(116)) {
    tmp = word($this, 'true', true);
  } else if (tmp0_subject === _Char___init__impl__6a9atx(102)) {
    tmp = word($this, 'false', false);
  } else if (tmp0_subject === _Char___init__impl__6a9atx(110)) {
    tmp = word($this, 'null', null);
  } else {
    tmp = number($this);
  }
  return tmp;
}
function items($this, close, item) {
  $this.ei_1 = $this.ei_1 + 1 | 0;
  if (peek($this) === close) {
    $this.ei_1 = $this.ei_1 + 1 | 0;
    return Unit_instance;
  }
  while (true) {
    item();
    if (peek($this) === close) {
      $this.ei_1 = $this.ei_1 + 1 | 0;
      return Unit_instance;
    }
    take_1($this, _Char___init__impl__6a9atx(44));
  }
}
function word($this, word, value) {
  if (!startsWith_0($this.di_1, word, $this.ei_1)) {
    fail($this);
  }
  $this.ei_1 = $this.ei_1 + word.length | 0;
  return value;
}
function number($this) {
  var tmp0_elvis_lhs = Json_getInstance().hi_1.z9($this.di_1, $this.ei_1);
  var tmp;
  if (tmp0_elvis_lhs == null) {
    fail($this);
  } else {
    tmp = tmp0_elvis_lhs;
  }
  var found = tmp;
  $this.ei_1 = $this.ei_1 + found.n1().length | 0;
  return toDouble(found.n1());
}
function string($this) {
  take_1($this, _Char___init__impl__6a9atx(34));
  // Inline function 'kotlin.text.buildString' call
  // Inline function 'kotlin.apply' call
  var this_0 = StringBuilder.f();
  $l$block: {
    while (true) {
      var tmp;
      if ($this.ei_1 < $this.di_1.length) {
        var _unary__edvuaz = $this.ei_1;
        $this.ei_1 = _unary__edvuaz + 1 | 0;
        tmp = charCodeAt($this.di_1, _unary__edvuaz);
      } else {
        fail($this);
      }
      var c = tmp;
      if (c === _Char___init__impl__6a9atx(34)) {
        break $l$block;
      } else if (c === _Char___init__impl__6a9atx(92))
        this_0.k7(escaped($this));
      else if (Char__compareTo_impl_ypi4mb(c, _Char___init__impl__6a9atx(32)) < 0) {
        fail($this);
      } else
        this_0.k7(c);
    }
  }
  return this_0.toString();
}
function escaped($this) {
  var tmp;
  if ($this.ei_1 < $this.di_1.length) {
    var _unary__edvuaz = $this.ei_1;
    $this.ei_1 = _unary__edvuaz + 1 | 0;
    tmp = charCodeAt($this.di_1, _unary__edvuaz);
  } else {
    fail($this);
  }
  var c = tmp;
  var tmp_0;
  if (c === _Char___init__impl__6a9atx(34) || (c === _Char___init__impl__6a9atx(92) || c === _Char___init__impl__6a9atx(47))) {
    tmp_0 = c;
  } else if (c === _Char___init__impl__6a9atx(98)) {
    tmp_0 = _Char___init__impl__6a9atx(8);
  } else if (c === _Char___init__impl__6a9atx(102)) {
    tmp_0 = _Char___init__impl__6a9atx(12);
  } else if (c === _Char___init__impl__6a9atx(110)) {
    tmp_0 = _Char___init__impl__6a9atx(10);
  } else if (c === _Char___init__impl__6a9atx(114)) {
    tmp_0 = _Char___init__impl__6a9atx(13);
  } else if (c === _Char___init__impl__6a9atx(116)) {
    tmp_0 = _Char___init__impl__6a9atx(9);
  } else if (c === _Char___init__impl__6a9atx(117)) {
    var tmp_1 = $this.ei_1;
    var tmp0 = $this.ei_1 + 4 | 0;
    // Inline function 'kotlin.comparisons.minOf' call
    var b = $this.di_1.length;
    var tmp$ret$0 = Math.min(tmp0, b);
    var hex = substring($this.di_1, tmp_1, tmp$ret$0);
    var tmp_2;
    if (hex.length < 4) {
      tmp_2 = true;
    } else {
      var tmp$ret$1;
      $l$block: {
        // Inline function 'kotlin.text.any' call
        var inductionVariable = 0;
        while (inductionVariable < charSequenceLength(hex)) {
          var element = charSequenceGet(hex, inductionVariable);
          inductionVariable = inductionVariable + 1 | 0;
          if (!contains_1('0123456789abcdefABCDEF', element)) {
            tmp$ret$1 = true;
            break $l$block;
          }
        }
        tmp$ret$1 = false;
      }
      tmp_2 = tmp$ret$1;
    }
    if (tmp_2) {
      fail($this);
    }
    $this.ei_1 = $this.ei_1 + 4 | 0;
    tmp_0 = numberToChar(toInt_0(hex, 16));
  } else {
    fail($this);
  }
  return tmp_0;
}
function Json$Reader$value$lambda(this$0, $$this$buildMap, $depth) {
  return () => {
    var key = string(this$0);
    take_1(this$0, _Char___init__impl__6a9atx(58));
    $$this$buildMap.b4(key, value_0(this$0, $depth + 1 | 0));
    return Unit_instance;
  };
}
function Json$Reader$value$lambda_0($$this$buildList, this$0, $depth) {
  return () => {
    $$this$buildList.v(value_0(this$0, $depth + 1 | 0));
    return Unit_instance;
  };
}
function write($this, $receiver, value) {
  if (value == null)
    $receiver.j7('null');
  else {
    var tmp;
    if (typeof value === 'boolean') {
      tmp = true;
    } else {
      tmp = typeof value === 'number';
    }
    if (tmp)
      $receiver.j7(toString_1(value));
    else {
      if (typeof value === 'string') {
        quote($this, $receiver, value);
      } else {
        if (isInterface(value, KtList)) {
          $receiver.k7(_Char___init__impl__6a9atx(91));
          // Inline function 'kotlin.collections.forEachIndexed' call
          var index = 0;
          var _iterator__ex2g4s = value.w();
          while (_iterator__ex2g4s.x()) {
            var item = _iterator__ex2g4s.y();
            var _unary__edvuaz = index;
            index = _unary__edvuaz + 1 | 0;
            if (checkIndexOverflow(_unary__edvuaz) > 0) {
              $receiver.k7(_Char___init__impl__6a9atx(44));
            }
            write(Json_getInstance(), $receiver, item);
          }
          $receiver.k7(_Char___init__impl__6a9atx(93));
        } else {
          if (isInterface(value, KtMap)) {
            $receiver.k7(_Char___init__impl__6a9atx(123));
            // Inline function 'kotlin.collections.forEachIndexed' call
            var index_0 = 0;
            var _iterator__ex2g4s_0 = value.q1().w();
            while (_iterator__ex2g4s_0.x()) {
              var item_0 = _iterator__ex2g4s_0.y();
              var _unary__edvuaz_0 = index_0;
              index_0 = _unary__edvuaz_0 + 1 | 0;
              var i = checkIndexOverflow(_unary__edvuaz_0);
              // Inline function 'kotlin.collections.component1' call
              var key = item_0.m1();
              // Inline function 'kotlin.collections.component2' call
              var item_1 = item_0.n1();
              if (i > 0) {
                $receiver.k7(_Char___init__impl__6a9atx(44));
              }
              var tmp_0 = Json_getInstance();
              quote(tmp_0, $receiver, (!(key == null) ? typeof key === 'string' : false) ? key : THROW_CCE());
              $receiver.k7(_Char___init__impl__6a9atx(58));
              write(Json_getInstance(), $receiver, item_1);
            }
            $receiver.k7(_Char___init__impl__6a9atx(125));
          } else {
            throw IllegalArgumentException.o('Not JSON');
          }
        }
      }
    }
  }
}
function quote($this, $receiver, text) {
  $receiver.k7(_Char___init__impl__6a9atx(34));
  var inductionVariable = 0;
  var last = text.length;
  while (inductionVariable < last) {
    var c = charCodeAt(text, inductionVariable);
    inductionVariable = inductionVariable + 1 | 0;
    if (c === _Char___init__impl__6a9atx(34) || c === _Char___init__impl__6a9atx(92))
      $receiver.k7(_Char___init__impl__6a9atx(92)).k7(c);
    else if (c === _Char___init__impl__6a9atx(10))
      $receiver.j7('\\n');
    else if (Char__compareTo_impl_ypi4mb(c, _Char___init__impl__6a9atx(32)) < 0) {
      var tmp = $receiver.j7('\\u');
      // Inline function 'kotlin.code' call
      var tmp$ret$0 = Char__toInt_impl_vasixd(c);
      tmp.j7(padStart(toString_2(tmp$ret$0, 16), 4, _Char___init__impl__6a9atx(48)));
    } else
      $receiver.k7(c);
  }
  $receiver.k7(_Char___init__impl__6a9atx(34));
}
var Json_instance;
function Json_getInstance() {
  if (Json_instance === VOID)
    new Json();
  return Json_instance;
}
function question$message(role, content) {
  return mapOf_0([to('role', role), to('content', content)]);
}
function MistralChat$answer$lambda(it) {
  // Inline function 'kotlin.collections.get' call
  var tmp = (isInterface(it, KtMap) ? it : THROW_CCE()).p1('text');
  var tmp0_elvis_lhs = (!(tmp == null) ? typeof tmp === 'string' : false) ? tmp : null;
  return tmp0_elvis_lhs == null ? '' : tmp0_elvis_lhs;
}
var MistralChat_instance;
function MistralChat_getInstance() {
  return MistralChat_instance;
}
function visibleStreak(streak, day, done, today) {
  return !done && !(day == null) && day < today ? 0 : streak;
}
function incrementCount(_this__u8e3s4) {
  return _this__u8e3s4 === 2147483647 ? _this__u8e3s4 : _this__u8e3s4 + 1 | 0;
}
function dayOfWeek(day) {
  // Inline function 'kotlin.mod' call
  var r = day % 7 | 0;
  return (((r + (7 & ((r ^ 7) & (r | (-r | 0))) >> 31) | 0) + 3 | 0) % 7 | 0) + 1 | 0;
}
var static_init_called_3;
function static_init_3() {
  if (static_init_called_3)
    return Unit_instance;
  static_init_called_3 = true;
  RepeatUnit_Day_instance = new RepeatUnit('Day', 0, 'day');
  RepeatUnit_Week_instance = new RepeatUnit('Week', 1, 'week');
  RepeatUnit_Month_instance = new RepeatUnit('Month', 2, 'month');
  RepeatUnit_Year_instance = new RepeatUnit('Year', 3, 'year');
  RepeatUnit_Weekday_instance = new RepeatUnit('Weekday', 4, 'weekday');
}
var RepeatUnit_Day_instance;
var RepeatUnit_Week_instance;
var RepeatUnit_Month_instance;
var RepeatUnit_Year_instance;
var RepeatUnit_Weekday_instance;
function valueOf(value) {
  static_init_3();
  switch (value) {
    case 'Day':
      return RepeatUnit_Day_getInstance();
    case 'Week':
      return RepeatUnit_Week_getInstance();
    case 'Month':
      return RepeatUnit_Month_getInstance();
    case 'Year':
      return RepeatUnit_Year_getInstance();
    case 'Weekday':
      return RepeatUnit_Weekday_getInstance();
    default:
      THROW_IAE('No enum constant me.pallino.logic.recurrence.RepeatUnit.' + value);
      break;
  }
}
function RepeatUnit_Day_getInstance() {
  static_init_3();
  return RepeatUnit_Day_instance;
}
function RepeatUnit_Week_getInstance() {
  static_init_3();
  return RepeatUnit_Week_instance;
}
function RepeatUnit_Month_getInstance() {
  static_init_3();
  return RepeatUnit_Month_instance;
}
function RepeatUnit_Year_getInstance() {
  static_init_3();
  return RepeatUnit_Year_instance;
}
function RepeatUnit_Weekday_getInstance() {
  static_init_3();
  return RepeatUnit_Weekday_instance;
}
var ReminderSchedule_instance;
function ReminderSchedule_getInstance() {
  if (ReminderSchedule_instance === VOID)
    new ReminderSchedule();
  return ReminderSchedule_instance;
}
var static_init_called_4;
function static_init_4() {
  if (static_init_called_4)
    return Unit_instance;
  static_init_called_4 = true;
  TaskField_Day_instance = new TaskField('Day', 0);
  TaskField_Time_instance = new TaskField('Time', 1);
  TaskField_Deadline_instance = new TaskField('Deadline', 2);
  TaskField_DeadlineTime_instance = new TaskField('DeadlineTime', 3);
  TaskField_Priority_instance = new TaskField('Priority', 4);
  TaskField_Location_instance = new TaskField('Location', 5);
  TaskField_Space_instance = new TaskField('Space', 6);
  TaskField_Project_instance = new TaskField('Project', 7);
}
var TaskField_Day_instance;
var TaskField_Time_instance;
var TaskField_Deadline_instance;
var TaskField_DeadlineTime_instance;
var TaskField_Priority_instance;
var TaskField_Location_instance;
var TaskField_Space_instance;
var TaskField_Project_instance;
function tidyDay(day, time, repeatStart, today) {
  var tmp1_elvis_lhs = day == null ? repeatStart : day;
  var tmp;
  if (tmp1_elvis_lhs == null) {
    // Inline function 'kotlin.takeIf' call
    var tmp_0;
    if (!(time == null)) {
      tmp_0 = today;
    } else {
      tmp_0 = null;
    }
    tmp = tmp_0;
  } else {
    tmp = tmp1_elvis_lhs;
  }
  return tmp;
}
function place(name) {
  var tmp;
  if (name == null) {
    tmp = null;
  } else {
    // Inline function 'kotlin.text.trim' call
    tmp = toString_1(trim(isCharSequence(name) ? name : THROW_CCE()));
  }
  var tmp1_safe_receiver = tmp;
  var tmp_0;
  if (tmp1_safe_receiver == null) {
    tmp_0 = null;
  } else {
    // Inline function 'kotlin.text.lowercase' call
    // Inline function 'kotlin.js.asDynamic' call
    tmp_0 = tmp1_safe_receiver.toLowerCase();
  }
  var tmp2_safe_receiver = tmp_0;
  var tmp_1;
  if (tmp2_safe_receiver == null) {
    tmp_1 = null;
  } else {
    // Inline function 'kotlin.text.ifEmpty' call
    var tmp_2;
    // Inline function 'kotlin.text.isEmpty' call
    if (charSequenceLength(tmp2_safe_receiver) === 0) {
      tmp_2 = null;
    } else {
      tmp_2 = tmp2_safe_receiver;
    }
    tmp_1 = tmp_2;
  }
  return tmp_1;
}
function same($this, a, b, test) {
  return a == null || b == null ? a == b : test(a, b);
}
function TaskField_Day_getInstance() {
  static_init_4();
  return TaskField_Day_instance;
}
function TaskField_Time_getInstance() {
  static_init_4();
  return TaskField_Time_instance;
}
function TaskField_Deadline_getInstance() {
  static_init_4();
  return TaskField_Deadline_instance;
}
function TaskField_DeadlineTime_getInstance() {
  static_init_4();
  return TaskField_DeadlineTime_instance;
}
function TaskField_Priority_getInstance() {
  static_init_4();
  return TaskField_Priority_instance;
}
function TaskField_Location_getInstance() {
  static_init_4();
  return TaskField_Location_instance;
}
function TaskField_Space_getInstance() {
  static_init_4();
  return TaskField_Space_instance;
}
function TaskField_Project_getInstance() {
  static_init_4();
  return TaskField_Project_instance;
}
function get_SPACES() {
  _init_properties_TidyText_kt__h1y1xl();
  return SPACES;
}
var SPACES;
function textOnAdd(_this__u8e3s4, written, places, now, parts, calendar, dateWordFor, projectKey) {
  _init_properties_TidyText_kt__h1y1xl();
  var before = textOnAdd$parse(places, now, calendar, parts, written);
  var today = dayOfMoment(now);
  var d = _this__u8e3s4.gk_1;
  var moved = _this__u8e3s4.ik(true);
  var dateChanged = d.j1(TaskField_Day_getInstance()) || d.j1(TaskField_Time_getInstance());
  var deadlineChanged = d.j1(TaskField_Deadline_getInstance()) || d.j1(TaskField_DeadlineTime_getInstance());
  var tmp;
  if (!deadlineChanged) {
    tmp = null;
  } else {
    var tmp0_safe_receiver = _this__u8e3s4.ek_1.yj_1;
    var tmp_0;
    if (tmp0_safe_receiver == null) {
      tmp_0 = null;
    } else {
      // Inline function 'kotlin.let' call
      var tmp_1 = textOnAdd$dayWord(today, calendar, dateWordFor, tmp0_safe_receiver);
      var tmp0_safe_receiver_0 = _this__u8e3s4.ek_1.zj_1;
      var tmp_2;
      if (tmp0_safe_receiver_0 == null) {
        tmp_2 = null;
      } else {
        // Inline function 'kotlin.let' call
        tmp_2 = hhmm(tmp0_safe_receiver_0);
      }
      tmp_0 = joinToString_0(listOfNotNull(['by', tmp_1, tmp_2]), ' ');
    }
    tmp = tmp_0;
  }
  var deadline = tmp;
  // Inline function 'kotlin.collections.flatMap' call
  var tmp0 = listOf_0([false, true]);
  // Inline function 'kotlin.collections.flatMapTo' call
  var destination = ArrayList.u();
  var _iterator__ex2g4s = tmp0.w();
  while (_iterator__ex2g4s.x()) {
    var element = _iterator__ex2g4s.y();
    var k = textOnAdd$kept(written, before, dateChanged, d, deadlineChanged, moved, element);
    var f = textOnAdd$fresh(d, dateChanged, _this__u8e3s4, today, calendar, dateWordFor, element);
    // Inline function 'kotlin.collections.map' call
    var this_0 = listOf_0([plus(listOf_0([_this__u8e3s4.ek_1.vj_1, k]), f), plus_0(plus(listOf(_this__u8e3s4.ek_1.vj_1), f), k)]);
    // Inline function 'kotlin.collections.mapTo' call
    var destination_0 = ArrayList.a1(collectionSizeOrDefault(this_0, 10));
    var _iterator__ex2g4s_0 = this_0.w();
    while (_iterator__ex2g4s_0.x()) {
      var item = _iterator__ex2g4s_0.y();
      // Inline function 'kotlin.collections.filter' call
      var tmp0_0 = plus(item, listOfNotNull_0(deadline));
      // Inline function 'kotlin.collections.filterTo' call
      var destination_1 = ArrayList.u();
      var _iterator__ex2g4s_1 = tmp0_0.w();
      while (_iterator__ex2g4s_1.x()) {
        var element_0 = _iterator__ex2g4s_1.y();
        // Inline function 'kotlin.text.isNotBlank' call
        if (!isBlank(element_0)) {
          destination_1.v(element_0);
        }
      }
      var tmp$ret$9 = joinToString_0(destination_1, ' ');
      destination_0.v(tmp$ret$9);
    }
    var list = destination_0;
    addAll(destination, list);
  }
  var ways = distinct(destination);
  var tmp_3;
  if (moved) {
    tmp_3 = null;
  } else {
    var tmp1_safe_receiver = before.kf_1;
    var tmp_4;
    if (tmp1_safe_receiver == null) {
      tmp_4 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_4 = projectKey(tmp1_safe_receiver);
    }
    tmp_3 = tmp_4;
  }
  var expectedProject = tmp_3;
  var tmp$ret$15;
  $l$block: {
    // Inline function 'kotlin.collections.firstOrNull' call
    var _iterator__ex2g4s_2 = ways.w();
    while (_iterator__ex2g4s_2.x()) {
      var element_1 = _iterator__ex2g4s_2.y();
      var p = textOnAdd$parse(places, now, calendar, parts, element_1);
      var tmp_5;
      var tmp_6;
      var tmp_7;
      var tmp_8;
      var tmp_9;
      var tmp_10;
      var tmp_11;
      var tmp_12;
      var tmp_13;
      if (p.fg_1 === _this__u8e3s4.ek_1.vj_1 && p.gg_1 == _this__u8e3s4.ek_1.wj_1 && minutes(p.ff_1) == _this__u8e3s4.ek_1.xj_1 && p.uf_1 == _this__u8e3s4.ek_1.yj_1) {
        var tmp_14 = minutes(p.uh());
        // Inline function 'kotlin.takeIf' call
        var this_1 = _this__u8e3s4.ek_1.zj_1;
        var tmp_15;
        if (!(_this__u8e3s4.ek_1.yj_1 == null)) {
          tmp_15 = this_1;
        } else {
          tmp_15 = null;
        }
        tmp_13 = tmp_14 == tmp_15;
      } else {
        tmp_13 = false;
      }
      if (tmp_13) {
        tmp_12 = p.if_1 == _this__u8e3s4.ek_1.ak_1;
      } else {
        tmp_12 = false;
      }
      if (tmp_12) {
        tmp_11 = place(p.xf_1) == place(_this__u8e3s4.ek_1.bk_1);
      } else {
        tmp_11 = false;
      }
      if (tmp_11) {
        var tmp0_safe_receiver_1 = p.kf_1;
        var tmp_16;
        if (tmp0_safe_receiver_1 == null) {
          tmp_16 = null;
        } else {
          // Inline function 'kotlin.let' call
          tmp_16 = projectKey(tmp0_safe_receiver_1);
        }
        tmp_10 = tmp_16 == expectedProject;
      } else {
        tmp_10 = false;
      }
      if (tmp_10) {
        tmp_9 = equals(p.lf_1, before.lf_1);
      } else {
        tmp_9 = false;
      }
      if (tmp_9) {
        tmp_8 = p.hg_1 === before.hg_1;
      } else {
        tmp_8 = false;
      }
      if (tmp_8) {
        tmp_7 = p.de_1 == before.de_1;
      } else {
        tmp_7 = false;
      }
      if (tmp_7) {
        tmp_6 = equals(p.vf_1, before.vf_1);
      } else {
        tmp_6 = false;
      }
      if (tmp_6) {
        tmp_5 = equals(p.he_1, before.he_1);
      } else {
        tmp_5 = false;
      }
      if (tmp_5) {
        tmp$ret$15 = element_1;
        break $l$block;
      }
    }
    tmp$ret$15 = null;
  }
  var tmp2_elvis_lhs = tmp$ret$15;
  return tmp2_elvis_lhs == null ? first(ways) : tmp2_elvis_lhs;
}
function minutes(time) {
  _init_properties_TidyText_kt__h1y1xl();
  var tmp;
  if (time == null) {
    tmp = null;
  } else {
    // Inline function 'kotlin.let' call
    tmp = ReminderSchedule_getInstance().oj(formatTime(time));
  }
  return tmp;
}
function textOnAdd$kept$goes($redate, dateChanged, d, deadlineChanged, moved, mark) {
  switch (mark.s1_1) {
    case 0:
      return $redate ? dateChanged : d.j1(TaskField_Day_getInstance());
    case 1:
      return $redate ? dateChanged : d.j1(TaskField_Time_getInstance());
    case 7:
      return deadlineChanged;
    case 2:
      return d.j1(TaskField_Priority_getInstance());
    case 10:
      return d.j1(TaskField_Location_getInstance());
    case 4:
      return moved;
    default:
      return false;
  }
}
function textOnAdd$parse($places, $now, $calendar, $parts, text) {
  return new TaskParse(text, $places, $now, $calendar, $parts);
}
function textOnAdd$dayWord(today, $calendar, $dateWordFor, day) {
  var tmp;
  var containsArg = day - today | 0;
  if (2 <= containsArg ? containsArg <= 6 : false) {
    // Inline function 'kotlin.text.lowercase' call
    // Inline function 'kotlin.js.asDynamic' call
    tmp = take_0($calendar.fd_1(day), 3).toLowerCase();
  } else {
    tmp = $dateWordFor(day, today);
  }
  return tmp;
}
function textOnAdd$kept($written, before, dateChanged, d, deadlineChanged, moved, redate) {
  var keep = booleanArray($written.length);
  // Inline function 'kotlin.collections.filterNot' call
  var tmp0 = before.mh();
  // Inline function 'kotlin.collections.filterNotTo' call
  var destination = ArrayList.u();
  var _iterator__ex2g4s = tmp0.w();
  while (_iterator__ex2g4s.x()) {
    var element = _iterator__ex2g4s.y();
    if (!textOnAdd$kept$goes(redate, dateChanged, d, deadlineChanged, moved, element.ob_1)) {
      destination.v(element);
    }
  }
  // Inline function 'kotlin.collections.forEach' call
  var _iterator__ex2g4s_0 = destination.w();
  while (_iterator__ex2g4s_0.x()) {
    var element_0 = _iterator__ex2g4s_0.y();
    var range = element_0.rb();
    // Inline function 'kotlin.collections.forEach' call
    var inductionVariable = range.qc_1;
    var last = range.rc_1;
    if (inductionVariable <= last)
      do {
        var element_1 = inductionVariable;
        inductionVariable = inductionVariable + 1 | 0;
        keep[element_1] = true;
      }
       while (!(element_1 === last));
  }
  // Inline function 'kotlin.collections.filter' call
  var tmp0_0 = before.mh();
  // Inline function 'kotlin.collections.filterTo' call
  var destination_0 = ArrayList.u();
  var _iterator__ex2g4s_1 = tmp0_0.w();
  while (_iterator__ex2g4s_1.x()) {
    var element_2 = _iterator__ex2g4s_1.y();
    if (textOnAdd$kept$goes(redate, dateChanged, d, deadlineChanged, moved, element_2.ob_1)) {
      destination_0.v(element_2);
    }
  }
  // Inline function 'kotlin.collections.forEach' call
  var _iterator__ex2g4s_2 = destination_0.w();
  while (_iterator__ex2g4s_2.x()) {
    var element_3 = _iterator__ex2g4s_2.y();
    var range_0 = element_3.rb();
    // Inline function 'kotlin.collections.forEach' call
    var inductionVariable_0 = range_0.qc_1;
    var last_0 = range_0.rc_1;
    if (inductionVariable_0 <= last_0)
      do {
        var element_4 = inductionVariable_0;
        inductionVariable_0 = inductionVariable_0 + 1 | 0;
        keep[element_4] = false;
      }
       while (!(element_4 === last_0));
  }
  // Inline function 'kotlin.text.buildString' call
  // Inline function 'kotlin.apply' call
  var this_0 = StringBuilder.f();
  var inductionVariable_1 = 0;
  var last_1 = charSequenceLength($written) - 1 | 0;
  if (inductionVariable_1 <= last_1)
    do {
      var i = inductionVariable_1;
      inductionVariable_1 = inductionVariable_1 + 1 | 0;
      this_0.k7(keep[i] ? charCodeAt($written, i) : _Char___init__impl__6a9atx(32));
    }
     while (inductionVariable_1 <= last_1);
  var tmp0_1 = this_0.toString();
  // Inline function 'kotlin.text.replace' call
  // Inline function 'kotlin.text.trim' call
  var this_1 = get_SPACES().aa(tmp0_1, ' ');
  return toString_1(trim(isCharSequence(this_1) ? this_1 : THROW_CCE()));
}
function textOnAdd$fresh(d, dateChanged, $this_textOnAdd, today, $calendar, $dateWordFor, redate) {
  // Inline function 'kotlin.collections.buildList' call
  // Inline function 'kotlin.collections.buildListInternal' call
  // Inline function 'kotlin.apply' call
  var this_0 = ArrayList.u();
  if (d.j1(TaskField_Day_getInstance()) || (redate && dateChanged)) {
    var tmp0_safe_receiver = $this_textOnAdd.ek_1.wj_1;
    if (tmp0_safe_receiver == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      this_0.v(textOnAdd$dayWord(today, $calendar, $dateWordFor, tmp0_safe_receiver));
    }
  }
  if (d.j1(TaskField_Time_getInstance()) || (redate && dateChanged)) {
    var tmp1_safe_receiver = $this_textOnAdd.ek_1.xj_1;
    if (tmp1_safe_receiver == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      this_0.v('at ' + hhmm(tmp1_safe_receiver));
    }
  }
  if (d.j1(TaskField_Priority_getInstance())) {
    var tmp2_safe_receiver = $this_textOnAdd.ek_1.ak_1;
    var tmp;
    if (tmp2_safe_receiver == null) {
      tmp = null;
    } else {
      // Inline function 'kotlin.takeIf' call
      var tmp_0;
      if (1 <= tmp2_safe_receiver ? tmp2_safe_receiver <= 3 : false) {
        tmp_0 = tmp2_safe_receiver;
      } else {
        tmp_0 = null;
      }
      tmp = tmp_0;
    }
    var tmp3_safe_receiver = tmp;
    if (tmp3_safe_receiver == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      this_0.v(prioMarks(tmp3_safe_receiver));
    }
  }
  if (d.j1(TaskField_Location_getInstance())) {
    var tmp4_safe_receiver = $this_textOnAdd.ek_1.bk_1;
    if (tmp4_safe_receiver == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      this_0.v('at ' + tmp4_safe_receiver);
    }
  }
  return this_0.h4();
}
var properties_initialized_TidyText_kt_d10tkp;
function _init_properties_TidyText_kt__h1y1xl() {
  if (!properties_initialized_TidyText_kt_d10tkp) {
    properties_initialized_TidyText_kt_d10tkp = true;
    SPACES = Regex.s9('\\s+');
  }
}
var MistralAi_instance;
function MistralAi_getInstance() {
  return MistralAi_instance;
}
var TaskReminders_instance;
function TaskReminders_getInstance() {
  return TaskReminders_instance;
}
function resolveTidyDay(day, time, repeatStart, today) {
  return tidyDay(day, time, repeatStart, today);
}
//region block: post-declaration
initMetadataForInterface(CharSequence, 'CharSequence');
initMetadataForInterface(Comparable, 'Comparable');
initMetadataForClass(Number_0, 'Number');
initMetadataForInterface(Sequence, 'Sequence');
initMetadataForClass(asSequence$$inlined$Sequence$1, VOID, VOID, VOID, [Sequence]);
initMetadataForClass(Char, 'Char', VOID, VOID, [Comparable]);
initMetadataForInterface(Collection, 'Collection');
initMetadataForInterface(KtSet, 'Set', VOID, VOID, [Collection]);
initMetadataForInterface(KtList, 'List', VOID, VOID, [Collection]);
initMetadataForInterface(Entry, 'Entry');
initMetadataForInterface(KtMap, 'Map');
initMetadataForCompanion(Companion);
initMetadataForClass(Enum, 'Enum', VOID, VOID, [Comparable]);
initMetadataForCompanion(Companion_0);
initMetadataForClass(Long, 'Long', VOID, VOID, [Comparable]);
initMetadataForInterface(FunctionAdapter, 'FunctionAdapter');
initMetadataForObject(Digit, 'Digit');
initMetadataForInterface(Comparator, 'Comparator');
initMetadataForObject(Unit, 'Unit');
initMetadataForClass(AbstractCollection, 'AbstractCollection', VOID, VOID, [Collection]);
initMetadataForClass(AbstractMutableCollection, 'AbstractMutableCollection', VOID, VOID, [Collection]);
initMetadataForClass(IteratorImpl, 'IteratorImpl');
initMetadataForClass(AbstractMutableList, 'AbstractMutableList', VOID, VOID, [KtList, Collection]);
initMetadataForClass(SubList, 'SubList');
initMetadataForClass(AbstractMap, 'AbstractMap', VOID, VOID, [KtMap]);
initMetadataForClass(AbstractMutableMap, 'AbstractMutableMap', VOID, VOID, [KtMap]);
initMetadataForClass(AbstractMutableSet, 'AbstractMutableSet', VOID, VOID, [KtSet, Collection]);
initMetadataForCompanion(Companion_1);
initMetadataForClass(ArrayList, 'ArrayList', ArrayList.u, VOID, [KtList, Collection]);
initMetadataForClass(HashMap, 'HashMap', HashMap.u4, VOID, [KtMap]);
initMetadataForClass(HashMapEntrySetBase, 'HashMapEntrySetBase', VOID, VOID, [KtSet, Collection]);
initMetadataForClass(HashMapEntrySet, 'HashMapEntrySet');
initMetadataForClass(HashSet, 'HashSet', HashSet.w5, VOID, [KtSet, Collection]);
initMetadataForCompanion(Companion_2);
initMetadataForClass(Itr, 'Itr');
initMetadataForClass(KeysItr, 'KeysItr');
initMetadataForClass(EntriesItr, 'EntriesItr');
initMetadataForClass(EntryRef, 'EntryRef', VOID, VOID, [Entry]);
initMetadataForInterface(InternalMap, 'InternalMap');
protoOf(InternalHashMap).s5 = containsAllEntries;
initMetadataForClass(InternalHashMap, 'InternalHashMap', InternalHashMap.f5, VOID, [InternalMap]);
initMetadataForObject(EmptyHolder, 'EmptyHolder');
initMetadataForClass(LinkedHashMap, 'LinkedHashMap', LinkedHashMap.x7, VOID, [KtMap]);
initMetadataForClass(LinkedHashSet, 'LinkedHashSet', LinkedHashSet.f1, VOID, [KtSet, Collection]);
initMetadataForClass(Exception, 'Exception', Exception.f8);
initMetadataForClass(RuntimeException, 'RuntimeException', RuntimeException.a8);
initMetadataForClass(UnsupportedOperationException, 'UnsupportedOperationException', UnsupportedOperationException.m4);
initMetadataForClass(IllegalArgumentException, 'IllegalArgumentException', IllegalArgumentException.e8);
initMetadataForClass(NoSuchElementException, 'NoSuchElementException', NoSuchElementException.d3);
initMetadataForClass(IndexOutOfBoundsException, 'IndexOutOfBoundsException', IndexOutOfBoundsException.j8);
initMetadataForClass(IllegalStateException, 'IllegalStateException', IllegalStateException.l8);
initMetadataForClass(ConcurrentModificationException, 'ConcurrentModificationException', ConcurrentModificationException.x6);
initMetadataForClass(ArithmeticException, 'ArithmeticException', ArithmeticException.p8);
initMetadataForClass(NumberFormatException, 'NumberFormatException', NumberFormatException.v8);
initMetadataForClass(NoWhenBranchMatchedException, 'NoWhenBranchMatchedException', NoWhenBranchMatchedException.l2);
initMetadataForClass(NullPointerException, 'NullPointerException', NullPointerException.p2);
initMetadataForClass(ClassCastException, 'ClassCastException', ClassCastException.t2);
initMetadataForClass(KClassImpl, 'KClassImpl');
initMetadataForClass(PrimitiveKClassImpl, 'PrimitiveKClassImpl');
initMetadataForObject(NothingKClassImpl, 'NothingKClassImpl');
initMetadataForInterface(KProperty1, 'KProperty1');
initMetadataForClass(StringBuilder, 'StringBuilder', StringBuilder.f, VOID, [CharSequence]);
initMetadataForCompanion(Companion_3);
initMetadataForClass(Regex, 'Regex');
initMetadataForClass(RegexOption, 'RegexOption');
initMetadataForClass(MatchGroup, 'MatchGroup');
initMetadataForInterface(MatchNamedGroupCollection, 'MatchNamedGroupCollection', VOID, VOID, [Collection]);
initMetadataForClass(findNext$1$groups$1, VOID, VOID, VOID, [MatchNamedGroupCollection]);
initMetadataForClass(AbstractList, 'AbstractList', VOID, VOID, [KtList]);
initMetadataForClass(findNext$1$groupValues$1);
initMetadataForInterface(MatchResult, 'MatchResult');
protoOf(findNext$1).cb = get_destructured;
initMetadataForClass(findNext$1, VOID, VOID, VOID, [MatchResult]);
initMetadataForClass(sam$kotlin_Comparator$0, 'sam$kotlin_Comparator$0', VOID, VOID, [Comparator, FunctionAdapter]);
initMetadataForClass(SubList_0, 'SubList');
initMetadataForClass(IteratorImpl_0, 'IteratorImpl');
initMetadataForCompanion(Companion_4);
initMetadataForCompanion(Companion_5);
initMetadataForCompanion(Companion_6);
initMetadataForObject(EmptyIterator, 'EmptyIterator');
initMetadataForObject(EmptyList, 'EmptyList', VOID, VOID, [KtList]);
initMetadataForInterface(MapWithDefault, 'MapWithDefault', VOID, VOID, [KtMap]);
initMetadataForObject(EmptyMap, 'EmptyMap', VOID, VOID, [KtMap]);
initMetadataForClass(IntIterator, 'IntIterator');
initMetadataForClass(TransformingSequence$iterator$1);
initMetadataForClass(TransformingSequence, 'TransformingSequence', VOID, VOID, [Sequence]);
initMetadataForClass(FilteringSequence$iterator$1);
initMetadataForClass(FilteringSequence, 'FilteringSequence', VOID, VOID, [Sequence]);
initMetadataForClass(GeneratorSequence$iterator$1);
initMetadataForClass(GeneratorSequence, 'GeneratorSequence', VOID, VOID, [Sequence]);
initMetadataForObject(EmptySet, 'EmptySet', VOID, VOID, [KtSet]);
initMetadataForObject(NaturalOrderComparator, 'NaturalOrderComparator', VOID, VOID, [Comparator]);
initMetadataForCompanion(Companion_7);
initMetadataForClass(IntProgression, 'IntProgression');
initMetadataForClass(IntRange, 'IntRange');
initMetadataForClass(IntProgressionIterator, 'IntProgressionIterator');
initMetadataForCompanion(Companion_8);
initMetadataForClass(Destructured, 'Destructured');
initMetadataForClass(UnsafeLazyImpl, 'UnsafeLazyImpl');
initMetadataForObject(UNINITIALIZED_VALUE, 'UNINITIALIZED_VALUE');
initMetadataForClass(Pair, 'Pair');
initMetadataForClass(AddCalendar, 'AddCalendar');
initMetadataForClass(DayPart, 'DayPart');
initMetadataForClass(DayParts, 'DayParts');
initMetadataForClass(ParsedRecurrence, 'ParsedRecurrence');
initMetadataForClass(Before, 'Before');
initMetadataForClass(At, 'At');
initMetadataForClass(TaskMark, 'TaskMark');
initMetadataForCompanion(Companion_9);
initMetadataForClass(sam$kotlin_Comparator$0_0, 'sam$kotlin_Comparator$0', VOID, VOID, [Comparator, FunctionAdapter]);
initMetadataForClass(TaskParse, 'TaskParse');
initMetadataForCompanion(Companion_10);
initMetadataForClass(AiStatus, 'AiStatus');
initMetadataForClass(Reader, 'Reader');
initMetadataForObject(Json, 'Json');
initMetadataForObject(MistralChat, 'MistralChat');
initMetadataForClass(HabitProgress, 'HabitProgress', HabitProgress);
initMetadataForClass(OccurrencePlan, 'OccurrencePlan');
initMetadataForClass(Recurrence, 'Recurrence', Recurrence);
initMetadataForClass(RecurrenceCalendar, 'RecurrenceCalendar');
initMetadataForClass(RepeatUnit, 'RepeatUnit');
initMetadataForObject(ReminderSchedule, 'ReminderSchedule');
initMetadataForClass(Reading, 'Reading');
initMetadataForClass(TaskField, 'TaskField');
initMetadataForClass(TidyReview, 'TidyReview');
initMetadataForClass(AddReading, 'AddReading');
initMetadataForClass(Alarm, 'Alarm');
initMetadataForClass(CompletedOccurrence, 'CompletedOccurrence');
initMetadataForClass(Mark, 'Mark');
initMetadataForObject(MistralAi, 'MistralAi');
initMetadataForClass(MistralAnswer, 'MistralAnswer');
initMetadataForClass(RepeatSchedule, 'RepeatSchedule');
initMetadataForObject(TaskReminders, 'TaskReminders');
initMetadataForClass(TidyReading, 'TidyReading');
initMetadataForClass(TidyDecision, 'TidyDecision');
//endregion
//region block: init
Companion_instance = new Companion();
Unit_instance = new Unit();
_stableSortingIsSupported = null;
Companion_instance_2 = new Companion_2();
Companion_instance_4 = new Companion_4();
Companion_instance_5 = new Companion_5();
Companion_instance_6 = new Companion_6();
EmptyIterator_instance = new EmptyIterator();
NaturalOrderComparator_instance = new NaturalOrderComparator();
Companion_instance_8 = new Companion_8();
UNINITIALIZED_VALUE_instance = new UNINITIALIZED_VALUE();
Companion_instance_10 = new Companion_10();
MistralChat_instance = new MistralChat();
MistralAi_instance = new MistralAi();
TaskReminders_instance = new TaskReminders();
//endregion
//region block: exports
MistralAi.getInstance = MistralAi_getInstance;
TaskReminders.getInstance = TaskReminders_getInstance;
export {
  AddReading as AddReading,
  Alarm as Alarm,
  CompletedOccurrence as CompletedOccurrence,
  Mark as Mark,
  MistralAi as MistralAi,
  MistralAnswer as MistralAnswer,
  RepeatSchedule as RepeatSchedule,
  TaskReminders as TaskReminders,
  resolveTidyDay as resolveTidyDay,
  TidyReading as TidyReading,
  TidyDecision as TidyDecision,
};
//endregion
