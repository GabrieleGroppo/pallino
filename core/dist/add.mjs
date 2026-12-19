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
    this.g1_1 = $this_asSequence;
  }
  w() {
    return this.g1_1.w();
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
    this.q1_1 = name;
    this.r1_1 = ordinal;
  }
  s1(other) {
    return compareTo(this.r1_1, other.r1_1);
  }
  d(other) {
    return this.s1(other instanceof Enum ? other : THROW_CCE());
  }
  equals(other) {
    return this === other;
  }
  hashCode() {
    return identityHashCode(this);
  }
  toString() {
    return this.q1_1;
  }
}
class Companion_0 {
  constructor() {
    Companion_instance_0 = this;
    this.t1_1 = new Long(0, -2147483648);
    this.u1_1 = new Long(-1, 2147483647);
    this.v1_1 = 8;
    this.w1_1 = 64;
  }
}
class Long extends Number_0 {
  constructor(low, high) {
    Companion_getInstance_0();
    super();
    this.x1_1 = low;
    this.y1_1 = high;
  }
  z1(other) {
    return compare(this, other);
  }
  d(other) {
    return this.z1(other instanceof Long ? other : THROW_CCE());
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
    tmp.u2_1 = new Int32Array([48, 1632, 1776, 1984, 2406, 2534, 2662, 2790, 2918, 3046, 3174, 3302, 3430, 3558, 3664, 3792, 3872, 4160, 4240, 6112, 6160, 6470, 6608, 6784, 6800, 6992, 7088, 7232, 7248, 42528, 43216, 43264, 43472, 43504, 43600, 44016, 65296]);
  }
}
class Comparator {}
class Unit {
  toString() {
    return 'kotlin.Unit';
  }
}
class AbstractCollection {
  static x2($box) {
    return createThis(this, $box);
  }
  i1(element) {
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
  j1(elements) {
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
        if (!this.i1(element)) {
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
  static w2() {
    return this.x2();
  }
  d1(elements) {
    this.y2();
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
  y2() {
  }
}
class IteratorImpl {
  constructor($outer) {
    this.b3_1 = $outer;
    this.z2_1 = 0;
    this.a3_1 = -1;
  }
  x() {
    return this.z2_1 < this.b3_1.z();
  }
  y() {
    if (!this.x())
      throw NoSuchElementException.c3();
    var tmp = this;
    var _unary__edvuaz = this.z2_1;
    this.z2_1 = _unary__edvuaz + 1 | 0;
    tmp.a3_1 = _unary__edvuaz;
    return this.b3_1.b1(this.a3_1);
  }
}
class AbstractMutableList extends AbstractMutableCollection {
  static j3() {
    var $this = this.w2();
    $this.i3_1 = 0;
    return $this;
  }
  v(element) {
    this.y2();
    this.m3(this.z(), element);
    return true;
  }
  w() {
    return new IteratorImpl(this);
  }
  i1(element) {
    return this.p3(element) >= 0;
  }
  p3(element) {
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
  k1(fromIndex, toIndex) {
    return SubList.h3(this, fromIndex, toIndex);
  }
  equals(other) {
    if (other === this)
      return true;
    if (!(!(other == null) ? isInterface(other, KtList) : false))
      return false;
    return Companion_instance_4.q3(this, other);
  }
  hashCode() {
    return Companion_instance_4.r3(this);
  }
}
class SubList extends AbstractMutableList {
  constructor(list, fromIndex, toIndex) {
    return new.target.h3(list, fromIndex, toIndex);
  }
  static h3(list, fromIndex, toIndex) {
    var $this = this.j3();
    $this.e3_1 = list;
    $this.f3_1 = fromIndex;
    $this.g3_1 = 0;
    Companion_instance_4.l3($this.f3_1, toIndex, $this.e3_1.z());
    $this.g3_1 = toIndex - $this.f3_1 | 0;
    return $this;
  }
  m3(index, element) {
    Companion_instance_4.n3(index, this.g3_1);
    this.e3_1.m3(this.f3_1 + index | 0, element);
    this.g3_1 = this.g3_1 + 1 | 0;
  }
  b1(index) {
    Companion_instance_4.o3(index, this.g3_1);
    return this.e3_1.b1(this.f3_1 + index | 0);
  }
  v2(index, element) {
    Companion_instance_4.o3(index, this.g3_1);
    return this.e3_1.v2(this.f3_1 + index | 0, element);
  }
  z() {
    return this.g3_1;
  }
  y2() {
    return this.e3_1.y2();
  }
}
class AbstractMap {
  static z3() {
    var $this = createThis(this);
    $this.x3_1 = null;
    $this.y3_1 = null;
    return $this;
  }
  n1(key) {
    return !(implFindEntry(this, key) == null);
  }
  b4(entry) {
    if (!(!(entry == null) ? isInterface(entry, Entry) : false))
      return false;
    var key = entry.l1();
    var value = entry.m1();
    // Inline function 'kotlin.collections.get' call
    var ourValue = (isInterface(this, KtMap) ? this : THROW_CCE()).o1(key);
    if (!equals(value, ourValue)) {
      return false;
    }
    var tmp;
    if (ourValue == null) {
      // Inline function 'kotlin.collections.containsKey' call
      tmp = !(isInterface(this, KtMap) ? this : THROW_CCE()).n1(key);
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
    var tmp0 = other.p1();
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
        if (!this.b4(element)) {
          tmp$ret$0 = false;
          break $l$block_0;
        }
      }
      tmp$ret$0 = true;
    }
    return tmp$ret$0;
  }
  o1(key) {
    var tmp0_safe_receiver = implFindEntry(this, key);
    return tmp0_safe_receiver == null ? null : tmp0_safe_receiver.m1();
  }
  hashCode() {
    return hashCode_0(this.p1());
  }
  e1() {
    return this.z() === 0;
  }
  z() {
    return this.p1().z();
  }
  toString() {
    var tmp = this.p1();
    return joinToString_0(tmp, ', ', '{', '}', VOID, VOID, AbstractMap$toString$lambda(this));
  }
}
class AbstractMutableMap extends AbstractMap {
  static w3() {
    var $this = this.z3();
    $this.u3_1 = null;
    $this.v3_1 = null;
    return $this;
  }
}
class AbstractMutableSet extends AbstractMutableCollection {
  static c4() {
    return this.w2();
  }
  equals(other) {
    if (other === this)
      return true;
    if (!(!(other == null) ? isInterface(other, KtSet) : false))
      return false;
    return Companion_instance_6.d4(this, other);
  }
  hashCode() {
    return Companion_instance_6.e4(this);
  }
}
class Companion_1 {
  constructor() {
    Companion_instance_1 = this;
    var tmp = this;
    // Inline function 'kotlin.also' call
    var this_0 = ArrayList.a1(0);
    this_0.t_1 = true;
    tmp.f4_1 = this_0;
  }
}
class ArrayList extends AbstractMutableList {
  constructor(array) {
    return new.target.t2(array);
  }
  static t2(array) {
    Companion_getInstance_1();
    var $this = this.j3();
    $this.s_1 = array;
    $this.t_1 = false;
    return $this;
  }
  static u() {
    Companion_getInstance_1();
    // Inline function 'kotlin.emptyArray' call
    var tmp$ret$0 = [];
    return this.t2(tmp$ret$0);
  }
  static a1(initialCapacity) {
    Companion_getInstance_1();
    // Inline function 'kotlin.emptyArray' call
    var tmp$ret$0 = [];
    var $this = this.t2(tmp$ret$0);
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
    return this.t2(tmp$ret$0);
  }
  g4() {
    this.y2();
    this.t_1 = true;
    return this.z() > 0 ? this : Companion_getInstance_1().f4_1;
  }
  z() {
    return this.s_1.length;
  }
  b1(index) {
    return this.s_1[rangeCheck(this, index)];
  }
  v2(index, element) {
    this.y2();
    rangeCheck(this, index);
    // Inline function 'kotlin.apply' call
    var this_0 = this.s_1[index];
    this.s_1[index] = element;
    return this_0;
  }
  v(element) {
    this.y2();
    // Inline function 'kotlin.js.asDynamic' call
    this.s_1.push(element);
    this.i3_1 = this.i3_1 + 1 | 0;
    return true;
  }
  m3(index, element) {
    this.y2();
    // Inline function 'kotlin.js.asDynamic' call
    this.s_1.splice(insertionRangeCheck(this, index), 0, element);
    this.i3_1 = this.i3_1 + 1 | 0;
  }
  d1(elements) {
    this.y2();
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
    this.i3_1 = this.i3_1 + 1 | 0;
    return true;
  }
  p3(element) {
    return indexOf(this.s_1, element);
  }
  toString() {
    return arrayToString(this.s_1);
  }
  h4() {
    return [].slice.call(this.s_1);
  }
  toArray() {
    return this.h4();
  }
  y2() {
    if (this.t_1)
      throw UnsupportedOperationException.l4();
  }
}
class HashMap extends AbstractMutableMap {
  static s4(internalMap) {
    var $this = this.w3();
    init_kotlin_collections_HashMap($this);
    $this.q4_1 = internalMap;
    return $this;
  }
  static t4() {
    return this.s4(InternalHashMap.e5());
  }
  static f5(initialCapacity, loadFactor) {
    return this.s4(InternalHashMap.g5(initialCapacity, loadFactor));
  }
  static h5(initialCapacity) {
    return this.f5(initialCapacity, 1.0);
  }
  n1(key) {
    return this.q4_1.i5(key);
  }
  p1() {
    var tmp0_elvis_lhs = this.r4_1;
    var tmp;
    if (tmp0_elvis_lhs == null) {
      // Inline function 'kotlin.also' call
      var this_0 = HashMapEntrySet.k5(this.q4_1);
      this.r4_1 = this_0;
      tmp = this_0;
    } else {
      tmp = tmp0_elvis_lhs;
    }
    return tmp;
  }
  o1(key) {
    return this.q4_1.o1(key);
  }
  a4(key, value) {
    return this.q4_1.a4(key, value);
  }
  z() {
    return this.q4_1.z();
  }
}
class HashMapEntrySetBase extends AbstractMutableSet {
  static m5(backing) {
    var $this = this.c4();
    $this.l5_1 = backing;
    return $this;
  }
  z() {
    return this.l5_1.z();
  }
  e1() {
    return this.l5_1.z() === 0;
  }
  o5(element) {
    return this.l5_1.q5(element);
  }
  i1(element) {
    if (!(!(element == null) ? isInterface(element, Entry) : false))
      return false;
    return this.o5((!(element == null) ? isInterface(element, Entry) : false) ? element : THROW_CCE());
  }
  p5(element) {
    throw UnsupportedOperationException.l4();
  }
  v(element) {
    return this.p5((!(element == null) ? isInterface(element, Entry) : false) ? element : THROW_CCE());
  }
  d1(elements) {
    throw UnsupportedOperationException.l4();
  }
  j1(elements) {
    return this.l5_1.r5(elements);
  }
  y2() {
    return this.l5_1.s5();
  }
}
class HashMapEntrySet extends HashMapEntrySetBase {
  constructor(backing) {
    return new.target.k5(backing);
  }
  static k5(backing) {
    return this.m5(backing);
  }
  w() {
    return this.l5_1.n5();
  }
}
class HashSet extends AbstractMutableSet {
  static u5(map) {
    var $this = this.c4();
    init_kotlin_collections_HashSet($this);
    $this.t5_1 = map;
    return $this;
  }
  static v5() {
    return this.u5(InternalHashMap.e5());
  }
  static w5(initialCapacity, loadFactor) {
    return this.u5(InternalHashMap.g5(initialCapacity, loadFactor));
  }
  static x5(initialCapacity) {
    return this.w5(initialCapacity, 1.0);
  }
  v(element) {
    return this.t5_1.a4(element, true) == null;
  }
  i1(element) {
    return this.t5_1.i5(element);
  }
  e1() {
    return this.t5_1.z() === 0;
  }
  w() {
    return this.t5_1.y5();
  }
  z() {
    return this.t5_1.z();
  }
}
class Companion_2 {
  constructor() {
    this.k6_1 = -1640531527;
    this.l6_1 = 8;
    this.m6_1 = 2;
    this.n6_1 = -1;
  }
}
class Itr {
  constructor(map) {
    this.o6_1 = map;
    this.p6_1 = 0;
    this.q6_1 = -1;
    this.r6_1 = this.o6_1.b5_1;
    this.s6();
  }
  s6() {
    while (this.p6_1 < this.o6_1.z4_1 && this.o6_1.w4_1[this.p6_1] < 0) {
      this.p6_1 = this.p6_1 + 1 | 0;
    }
  }
  x() {
    return this.p6_1 < this.o6_1.z4_1;
  }
  t6() {
    if (!(this.o6_1.b5_1 === this.r6_1))
      throw ConcurrentModificationException.u6();
  }
}
class KeysItr extends Itr {
  y() {
    this.t6();
    if (this.p6_1 >= this.o6_1.z4_1)
      throw NoSuchElementException.c3();
    var tmp = this;
    var _unary__edvuaz = this.p6_1;
    this.p6_1 = _unary__edvuaz + 1 | 0;
    tmp.q6_1 = _unary__edvuaz;
    var result = this.o6_1.u4_1[this.q6_1];
    this.s6();
    return result;
  }
}
class EntriesItr extends Itr {
  y() {
    this.t6();
    if (this.p6_1 >= this.o6_1.z4_1)
      throw NoSuchElementException.c3();
    var tmp = this;
    var _unary__edvuaz = this.p6_1;
    this.p6_1 = _unary__edvuaz + 1 | 0;
    tmp.q6_1 = _unary__edvuaz;
    var result = new EntryRef(this.o6_1, this.q6_1);
    this.s6();
    return result;
  }
  d7() {
    if (this.p6_1 >= this.o6_1.z4_1)
      throw NoSuchElementException.c3();
    var tmp = this;
    var _unary__edvuaz = this.p6_1;
    this.p6_1 = _unary__edvuaz + 1 | 0;
    tmp.q6_1 = _unary__edvuaz;
    // Inline function 'kotlin.hashCode' call
    var tmp0_safe_receiver = this.o6_1.u4_1[this.q6_1];
    var tmp1_elvis_lhs = tmp0_safe_receiver == null ? null : hashCode_0(tmp0_safe_receiver);
    var tmp_0 = tmp1_elvis_lhs == null ? 0 : tmp1_elvis_lhs;
    // Inline function 'kotlin.hashCode' call
    var tmp0_safe_receiver_0 = ensureNotNull(this.o6_1.v4_1)[this.q6_1];
    var tmp1_elvis_lhs_0 = tmp0_safe_receiver_0 == null ? null : hashCode_0(tmp0_safe_receiver_0);
    var result = tmp_0 ^ (tmp1_elvis_lhs_0 == null ? 0 : tmp1_elvis_lhs_0);
    this.s6();
    return result;
  }
  e7(sb) {
    if (this.p6_1 >= this.o6_1.z4_1)
      throw NoSuchElementException.c3();
    var tmp = this;
    var _unary__edvuaz = this.p6_1;
    this.p6_1 = _unary__edvuaz + 1 | 0;
    tmp.q6_1 = _unary__edvuaz;
    var key = this.o6_1.u4_1[this.q6_1];
    if (equals(key, this.o6_1))
      sb.g7('(this Map)');
    else
      sb.f7(key);
    sb.h7(_Char___init__impl__6a9atx(61));
    var value = ensureNotNull(this.o6_1.v4_1)[this.q6_1];
    if (equals(value, this.o6_1))
      sb.g7('(this Map)');
    else
      sb.f7(value);
    this.s6();
  }
}
class EntryRef {
  constructor(map, index) {
    this.d6_1 = map;
    this.e6_1 = index;
    this.f6_1 = this.d6_1.b5_1;
  }
  l1() {
    checkForComodification(this);
    return this.d6_1.u4_1[this.e6_1];
  }
  m1() {
    checkForComodification(this);
    return ensureNotNull(this.d6_1.v4_1)[this.e6_1];
  }
  equals(other) {
    var tmp;
    var tmp_0;
    if (!(other == null) ? isInterface(other, Entry) : false) {
      tmp_0 = equals(other.l1(), this.l1());
    } else {
      tmp_0 = false;
    }
    if (tmp_0) {
      tmp = equals(other.m1(), this.m1());
    } else {
      tmp = false;
    }
    return tmp;
  }
  hashCode() {
    // Inline function 'kotlin.hashCode' call
    var tmp0_safe_receiver = this.l1();
    var tmp1_elvis_lhs = tmp0_safe_receiver == null ? null : hashCode_0(tmp0_safe_receiver);
    var tmp = tmp1_elvis_lhs == null ? 0 : tmp1_elvis_lhs;
    // Inline function 'kotlin.hashCode' call
    var tmp0_safe_receiver_0 = this.m1();
    var tmp1_elvis_lhs_0 = tmp0_safe_receiver_0 == null ? null : hashCode_0(tmp0_safe_receiver_0);
    return tmp ^ (tmp1_elvis_lhs_0 == null ? 0 : tmp1_elvis_lhs_0);
  }
  toString() {
    return toString_0(this.l1()) + '=' + toString_0(this.m1());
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
        tmp_0 = this.l7(entry);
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
    return new.target.i7(keysArray, valuesArray, presenceArray, hashArray, maxProbeDistance, length);
  }
  static i7(keysArray, valuesArray, presenceArray, hashArray, maxProbeDistance, length) {
    var $this = createThis(this);
    $this.u4_1 = keysArray;
    $this.v4_1 = valuesArray;
    $this.w4_1 = presenceArray;
    $this.x4_1 = hashArray;
    $this.y4_1 = maxProbeDistance;
    $this.z4_1 = length;
    $this.a5_1 = computeShift(Companion_instance_2, _get_hashSize__tftcho($this));
    $this.b5_1 = 0;
    $this.c5_1 = 0;
    $this.d5_1 = false;
    return $this;
  }
  z() {
    return this.c5_1;
  }
  static e5() {
    return this.j7(8);
  }
  static j7(initialCapacity) {
    return this.i7(arrayOfUninitializedElements(initialCapacity), null, new Int32Array(initialCapacity), new Int32Array(computeHashSize(Companion_instance_2, initialCapacity)), 2, 0);
  }
  static g5(initialCapacity, loadFactor) {
    var $this = this.j7(initialCapacity);
    // Inline function 'kotlin.require' call
    if (!(loadFactor > 0)) {
      var message = 'Non-positive load factor: ' + loadFactor;
      throw IllegalArgumentException.o(toString_1(message));
    }
    return $this;
  }
  o1(key) {
    var index = findKey(this, key);
    if (index < 0)
      return null;
    return ensureNotNull(this.v4_1)[index];
  }
  i5(key) {
    return findKey(this, key) >= 0;
  }
  a4(key, value) {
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
    var it = this.n5();
    while (it.x()) {
      result = result + it.d7() | 0;
    }
    return result;
  }
  toString() {
    var sb = StringBuilder.k7(2 + imul_0(this.c5_1, 3) | 0);
    sb.g7('{');
    var i = 0;
    var it = this.n5();
    while (it.x()) {
      if (i > 0) {
        sb.g7(', ');
      }
      it.e7(sb);
      i = i + 1 | 0;
    }
    sb.g7('}');
    return sb.toString();
  }
  s5() {
    if (this.d5_1)
      throw UnsupportedOperationException.l4();
  }
  q5(entry) {
    var index = findKey(this, entry.l1());
    if (index < 0)
      return false;
    return equals(ensureNotNull(this.v4_1)[index], entry.m1());
  }
  l7(entry) {
    return this.q5(isInterface(entry, Entry) ? entry : THROW_CCE());
  }
  y5() {
    return new KeysItr(this);
  }
  n5() {
    return new EntriesItr(this);
  }
}
class LinkedHashMap extends HashMap {
  static s7() {
    var $this = this.t4();
    init_kotlin_collections_LinkedHashMap($this);
    return $this;
  }
  static t7(initialCapacity) {
    var $this = this.h5(initialCapacity);
    init_kotlin_collections_LinkedHashMap($this);
    return $this;
  }
}
class LinkedHashSet extends HashSet {
  static f1() {
    var $this = this.v5();
    init_kotlin_collections_LinkedHashSet($this);
    return $this;
  }
  static u7(initialCapacity, loadFactor) {
    var $this = this.w5(initialCapacity, loadFactor);
    init_kotlin_collections_LinkedHashSet($this);
    return $this;
  }
  static q(initialCapacity) {
    return this.u7(initialCapacity, 1.0);
  }
  y2() {
    return this.t5_1.s5();
  }
}
class Exception extends Error {
  static a8() {
    var $this = createExternalThis(this, Error, [null]);
    setPropertiesToThrowableInstance($this);
    init_kotlin_Exception($this);
    return $this;
  }
  static c2(message) {
    var $this = createExternalThis(this, Error, [message]);
    setPropertiesToThrowableInstance($this, message);
    init_kotlin_Exception($this);
    return $this;
  }
}
class RuntimeException extends Exception {
  static v7() {
    var $this = this.a8();
    init_kotlin_RuntimeException($this);
    return $this;
  }
  static i6(message) {
    var $this = this.c2(message);
    init_kotlin_RuntimeException($this);
    return $this;
  }
}
class UnsupportedOperationException extends RuntimeException {
  static l4() {
    var $this = this.v7();
    init_kotlin_UnsupportedOperationException($this);
    return $this;
  }
  static w7(message) {
    var $this = this.i6(message);
    init_kotlin_UnsupportedOperationException($this);
    return $this;
  }
}
class IllegalArgumentException extends RuntimeException {
  static z7() {
    var $this = this.v7();
    init_kotlin_IllegalArgumentException($this);
    return $this;
  }
  static o(message) {
    var $this = this.i6(message);
    init_kotlin_IllegalArgumentException($this);
    return $this;
  }
}
class NoSuchElementException extends RuntimeException {
  static c3() {
    var $this = this.v7();
    init_kotlin_NoSuchElementException($this);
    return $this;
  }
  static k(message) {
    var $this = this.i6(message);
    init_kotlin_NoSuchElementException($this);
    return $this;
  }
}
class IndexOutOfBoundsException extends RuntimeException {
  static e8() {
    var $this = this.v7();
    init_kotlin_IndexOutOfBoundsException($this);
    return $this;
  }
  static f8(message) {
    var $this = this.i6(message);
    init_kotlin_IndexOutOfBoundsException($this);
    return $this;
  }
}
class IllegalStateException extends RuntimeException {
  static g8() {
    var $this = this.v7();
    init_kotlin_IllegalStateException($this);
    return $this;
  }
  static g2(message) {
    var $this = this.i6(message);
    init_kotlin_IllegalStateException($this);
    return $this;
  }
}
class ConcurrentModificationException extends RuntimeException {
  static u6() {
    var $this = this.v7();
    init_kotlin_ConcurrentModificationException($this);
    return $this;
  }
  static c6(message) {
    var $this = this.i6(message);
    init_kotlin_ConcurrentModificationException($this);
    return $this;
  }
}
class ArithmeticException extends RuntimeException {
  static k8() {
    var $this = this.v7();
    init_kotlin_ArithmeticException($this);
    return $this;
  }
  static l8(message) {
    var $this = this.i6(message);
    init_kotlin_ArithmeticException($this);
    return $this;
  }
}
class NumberFormatException extends IllegalArgumentException {
  static q8() {
    var $this = this.z7();
    init_kotlin_NumberFormatException($this);
    return $this;
  }
  static r8(message) {
    var $this = this.o(message);
    init_kotlin_NumberFormatException($this);
    return $this;
  }
}
class NoWhenBranchMatchedException extends RuntimeException {
  static k2() {
    var $this = this.v7();
    init_kotlin_NoWhenBranchMatchedException($this);
    return $this;
  }
}
class NullPointerException extends RuntimeException {
  static o2() {
    var $this = this.v7();
    init_kotlin_NullPointerException($this);
    return $this;
  }
}
class ClassCastException extends RuntimeException {
  static s2() {
    var $this = this.v7();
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
        tmp = (equals(this.v8(), other.v8()) && this.w8() == other.w8());
      } else {
        tmp = false;
      }
    }
    return tmp;
  }
  hashCode() {
    var tmp0_safe_receiver = this.w8();
    var tmp1_elvis_lhs = tmp0_safe_receiver == null ? null : getStringHashCode(tmp0_safe_receiver);
    return tmp1_elvis_lhs == null ? 0 : tmp1_elvis_lhs;
  }
  toString() {
    return 'class ' + this.w8();
  }
}
class PrimitiveKClassImpl extends KClassImpl {
  constructor(jClass, simpleName, isInstanceFunction) {
    super();
    this.s8_1 = jClass;
    this.t8_1 = simpleName;
    this.u8_1 = isInstanceFunction;
  }
  v8() {
    return this.s8_1;
  }
  w8() {
    return this.t8_1;
  }
}
class NothingKClassImpl extends KClassImpl {}
class KProperty1 {}
class StringBuilder {
  constructor(content) {
    return new.target.x8(content);
  }
  static x8(content) {
    var $this = createThis(this);
    $this.e_1 = content;
    return $this;
  }
  static k7(capacity) {
    return this.f();
  }
  static f() {
    return this.x8('');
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
      throw IndexOutOfBoundsException.f8('index: ' + index + ', length: ' + this.a() + '}');
    }
    return tmp;
  }
  c(startIndex, endIndex) {
    return substring(this.e_1, startIndex, endIndex);
  }
  h7(value) {
    this.e_1 = this.e_1 + toString(value);
    return this;
  }
  g(value) {
    this.e_1 = this.e_1 + toString_0(value);
    return this;
  }
  y8(value, startIndex, endIndex) {
    return this.z8(value == null ? 'null' : value, startIndex, endIndex);
  }
  f7(value) {
    this.e_1 = this.e_1 + toString_0(value);
    return this;
  }
  g7(value) {
    var tmp = this;
    var tmp_0 = this.e_1;
    tmp.e_1 = tmp_0 + (value == null ? 'null' : value);
    return this;
  }
  toString() {
    return this.e_1;
  }
  z8(value, startIndex, endIndex) {
    var stringCsq = toString_1(value);
    Companion_instance_4.a9(startIndex, endIndex, stringCsq.length);
    this.e_1 = this.e_1 + substring(stringCsq, startIndex, endIndex);
    return this;
  }
}
class Companion_3 {
  constructor() {
    Companion_instance_3 = this;
    this.g9_1 = new RegExp('[\\\\^$*+?.()|[\\]{}]', 'g');
    this.h9_1 = new RegExp('[\\\\$]', 'g');
    this.i9_1 = new RegExp('\\$', 'g');
  }
  j9(literal) {
    // Inline function 'kotlin.text.nativeReplace' call
    var pattern = this.g9_1;
    // Inline function 'kotlin.js.asDynamic' call
    return literal.replace(pattern, '\\$&');
  }
}
class Regex {
  constructor(pattern, options) {
    return new.target.l9(pattern, options);
  }
  static l9(pattern, options) {
    Companion_getInstance_3();
    var $this = createThis(this);
    $this.b9_1 = pattern;
    $this.c9_1 = toSet_0(options);
    $this.d9_1 = new RegExp(pattern, toFlags(options, 'gu'));
    $this.e9_1 = null;
    $this.f9_1 = null;
    return $this;
  }
  static m9(pattern, option) {
    Companion_getInstance_3();
    return this.l9(pattern, setOf(option));
  }
  static n9(pattern) {
    Companion_getInstance_3();
    return this.l9(pattern, emptySet());
  }
  o9(input) {
    reset(this.d9_1);
    var match = this.d9_1.exec(toString_1(input));
    return !(match == null) && match.index === 0 && this.d9_1.lastIndex === charSequenceLength(input);
  }
  p9(input) {
    reset(this.d9_1);
    return this.d9_1.test(toString_1(input));
  }
  k9(input, startIndex) {
    if (startIndex < 0 || startIndex > charSequenceLength(input)) {
      throw IndexOutOfBoundsException.f8('Start index out of bounds: ' + startIndex + ', input length: ' + charSequenceLength(input));
    }
    return findNext(this.d9_1, toString_1(input), startIndex, this.d9_1);
  }
  q9(input, startIndex, $super) {
    startIndex = startIndex === VOID ? 0 : startIndex;
    return $super === VOID ? this.k9(input, startIndex) : $super.k9.call(this, input, startIndex);
  }
  r9(input, startIndex) {
    if (startIndex < 0 || startIndex > charSequenceLength(input)) {
      throw IndexOutOfBoundsException.f8('Start index out of bounds: ' + startIndex + ', input length: ' + charSequenceLength(input));
    }
    var tmp = Regex$findAll$lambda(this, input, startIndex);
    return generateSequence(tmp, Regex$findAll$lambda_0);
  }
  s9(input, startIndex, $super) {
    startIndex = startIndex === VOID ? 0 : startIndex;
    return $super === VOID ? this.r9(input, startIndex) : $super.r9.call(this, input, startIndex);
  }
  t9(input) {
    return findNext(initMatchesEntirePattern(this), toString_1(input), 0, this.d9_1);
  }
  u9(input, index) {
    if (index < 0 || index > charSequenceLength(input)) {
      throw IndexOutOfBoundsException.f8('index out of bounds: ' + index + ', input length: ' + charSequenceLength(input));
    }
    return findNext(initStickyPattern(this), toString_1(input), index, this.d9_1);
  }
  v9(input, replacement) {
    if (!contains_1(replacement, _Char___init__impl__6a9atx(92)) && !contains_1(replacement, _Char___init__impl__6a9atx(36))) {
      var tmp0 = toString_1(input);
      // Inline function 'kotlin.text.nativeReplace' call
      var pattern = this.d9_1;
      // Inline function 'kotlin.js.asDynamic' call
      return tmp0.replace(pattern, replacement);
    }
    return this.w9(input, Regex$replace$lambda(replacement));
  }
  w9(input, transform) {
    var match = this.q9(input);
    if (match == null)
      return toString_1(input);
    var lastStart = 0;
    var length = charSequenceLength(input);
    var sb = StringBuilder.k7(length);
    do {
      var foundMatch = ensureNotNull(match);
      sb.y8(input, lastStart, foundMatch.x9().ba());
      sb.g(transform(foundMatch));
      lastStart = foundMatch.x9().ca() + 1 | 0;
      match = foundMatch.y();
    }
     while (lastStart < length && !(match == null));
    if (lastStart < length) {
      sb.y8(input, lastStart, length);
    }
    return sb.toString();
  }
  toString() {
    return this.d9_1.toString();
  }
}
class RegexOption extends Enum {
  constructor(name, ordinal, value) {
    super(name, ordinal);
    this.fa_1 = value;
  }
}
class MatchGroup {
  constructor(value) {
    this.ha_1 = value;
  }
  toString() {
    return 'MatchGroup(value=' + this.ha_1 + ')';
  }
  hashCode() {
    return getStringHashCode(this.ha_1);
  }
  equals(other) {
    if (this === other)
      return true;
    if (!(other instanceof MatchGroup))
      return false;
    if (!(this.ha_1 === other.ha_1))
      return false;
    return true;
  }
}
class MatchNamedGroupCollection {}
class findNext$1$groups$1 extends AbstractCollection {
  constructor($match, this$0) {
    return new.target.sa($match, this$0);
  }
  static sa($match, this$0, $box) {
    if ($box === VOID)
      $box = {};
    $box.ja_1 = $match;
    $box.ka_1 = this$0;
    return this.x2($box);
  }
  z() {
    return this.ja_1.length;
  }
  w() {
    var tmp = asSequence(get_indices(this));
    return map(tmp, findNext$o$groups$o$iterator$lambda(this)).w();
  }
  b1(index) {
    // Inline function 'kotlin.js.get' call
    // Inline function 'kotlin.js.asDynamic' call
    var tmp0_safe_receiver = this.ja_1[index];
    var tmp;
    if (tmp0_safe_receiver == null) {
      tmp = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp = new MatchGroup(tmp0_safe_receiver);
    }
    return tmp;
  }
  ia(name) {
    // Inline function 'kotlin.js.asDynamic' call
    var tmp0_elvis_lhs = this.ja_1.groups;
    var tmp;
    if (tmp0_elvis_lhs == null) {
      throw IllegalArgumentException.o('Capturing group with name {' + name + '} does not exist. No named capturing group was defined in Regex');
    } else {
      tmp = tmp0_elvis_lhs;
    }
    var groups = tmp;
    if (!hasOwnPrototypeProperty(this.ka_1, groups, name))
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
  static va($box) {
    return this.x2($box);
  }
  w() {
    return new IteratorImpl_0(this);
  }
  k1(fromIndex, toIndex) {
    return SubList_0.db(this, fromIndex, toIndex);
  }
  equals(other) {
    if (other === this)
      return true;
    if (!(!(other == null) ? isInterface(other, KtList) : false))
      return false;
    return Companion_instance_4.q3(this, other);
  }
  hashCode() {
    return Companion_instance_4.r3(this);
  }
}
class findNext$1$groupValues$1 extends AbstractList {
  constructor($match) {
    return new.target.ua($match);
  }
  static ua($match, $box) {
    if ($box === VOID)
      $box = {};
    $box.ta_1 = $match;
    return this.va($box);
  }
  z() {
    return this.ta_1.length;
  }
  b1(index) {
    // Inline function 'kotlin.js.get' call
    // Inline function 'kotlin.js.asDynamic' call
    var tmp0_elvis_lhs = this.ta_1[index];
    return tmp0_elvis_lhs == null ? '' : tmp0_elvis_lhs;
  }
}
class MatchResult {}
function get_destructured() {
  return new Destructured(this);
}
class findNext$1 {
  constructor($range, $match, $nextPattern, $input) {
    this.oa_1 = $range;
    this.pa_1 = $match;
    this.qa_1 = $nextPattern;
    this.ra_1 = $input;
    this.la_1 = $range;
    var tmp = this;
    tmp.ma_1 = findNext$1$groups$1.sa($match, this);
    this.na_1 = null;
  }
  x9() {
    return this.la_1;
  }
  m1() {
    // Inline function 'kotlin.js.get' call
    // Inline function 'kotlin.js.asDynamic' call
    var tmp$ret$0 = this.pa_1[0];
    return ensureNotNull(tmp$ret$0);
  }
  ga() {
    return this.ma_1;
  }
  wa() {
    if (this.na_1 == null) {
      var tmp = this;
      tmp.na_1 = findNext$1$groupValues$1.ua(this.pa_1);
    }
    return ensureNotNull(this.na_1);
  }
  y() {
    return findNext(this.qa_1, this.ra_1, this.oa_1.e1() ? advanceToNextCharacter(this, this.oa_1.ba()) : this.oa_1.ca() + 1 | 0, this.qa_1);
  }
}
class sam$kotlin_Comparator$0 {
  constructor(function_0) {
    this.ya_1 = function_0;
  }
  za(a, b) {
    return this.ya_1(a, b);
  }
  compare(a, b) {
    return this.za(a, b);
  }
  a2() {
    return this.ya_1;
  }
  equals(other) {
    var tmp;
    if (!(other == null) ? isInterface(other, Comparator) : false) {
      var tmp_0;
      if (!(other == null) ? isInterface(other, FunctionAdapter) : false) {
        tmp_0 = equals(this.a2(), other.a2());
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
    return hashCode_0(this.a2());
  }
}
class SubList_0 extends AbstractList {
  constructor(list, fromIndex, toIndex) {
    return new.target.db(list, fromIndex, toIndex);
  }
  static db(list, fromIndex, toIndex) {
    var $this = this.va();
    $this.ab_1 = list;
    $this.bb_1 = fromIndex;
    $this.cb_1 = 0;
    Companion_instance_4.l3($this.bb_1, toIndex, $this.ab_1.z());
    $this.cb_1 = toIndex - $this.bb_1 | 0;
    return $this;
  }
  b1(index) {
    Companion_instance_4.o3(index, this.cb_1);
    return this.ab_1.b1(this.bb_1 + index | 0);
  }
  z() {
    return this.cb_1;
  }
  k1(fromIndex, toIndex) {
    Companion_instance_4.l3(fromIndex, toIndex, this.cb_1);
    return SubList_0.db(this.ab_1, this.bb_1 + fromIndex | 0, this.bb_1 + toIndex | 0);
  }
}
class IteratorImpl_0 {
  constructor($outer) {
    this.fb_1 = $outer;
    this.eb_1 = 0;
  }
  x() {
    return this.eb_1 < this.fb_1.z();
  }
  y() {
    if (!this.x())
      throw NoSuchElementException.c3();
    var _unary__edvuaz = this.eb_1;
    this.eb_1 = _unary__edvuaz + 1 | 0;
    return this.fb_1.b1(_unary__edvuaz);
  }
}
class Companion_4 {
  constructor() {
    this.k3_1 = 2147483639;
  }
  o3(index, size) {
    if (index < 0 || index >= size) {
      throw IndexOutOfBoundsException.f8('index: ' + index + ', size: ' + size);
    }
  }
  n3(index, size) {
    if (index < 0 || index > size) {
      throw IndexOutOfBoundsException.f8('index: ' + index + ', size: ' + size);
    }
  }
  l3(fromIndex, toIndex, size) {
    if (fromIndex < 0 || toIndex > size) {
      throw IndexOutOfBoundsException.f8('fromIndex: ' + fromIndex + ', toIndex: ' + toIndex + ', size: ' + size);
    }
    if (fromIndex > toIndex) {
      throw IllegalArgumentException.o('fromIndex: ' + fromIndex + ' > toIndex: ' + toIndex);
    }
  }
  a9(startIndex, endIndex, size) {
    if (startIndex < 0 || endIndex > size) {
      throw IndexOutOfBoundsException.f8('startIndex: ' + startIndex + ', endIndex: ' + endIndex + ', size: ' + size);
    }
    if (startIndex > endIndex) {
      throw IllegalArgumentException.o('startIndex: ' + startIndex + ' > endIndex: ' + endIndex);
    }
  }
  j6(oldCapacity, minCapacity) {
    var newCapacity = oldCapacity + (oldCapacity >> 1) | 0;
    if ((newCapacity - minCapacity | 0) < 0)
      newCapacity = minCapacity;
    if ((newCapacity - 2147483639 | 0) > 0)
      newCapacity = minCapacity > 2147483639 ? 2147483647 : 2147483639;
    return newCapacity;
  }
  r3(c) {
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
  q3(c, other) {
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
  e4(c) {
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
  d4(c, other) {
    if (!(c.z() === other.z()))
      return false;
    return c.j1(other);
  }
}
class EmptyIterator {
  x() {
    return false;
  }
  y() {
    throw NoSuchElementException.c3();
  }
}
class EmptyList {
  constructor() {
    EmptyList_instance = this;
    this.gb_1 = new Long(-1478467534, -1720727600);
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
  b1(index) {
    throw IndexOutOfBoundsException.f8("Empty list doesn't contain element at index " + index + '.');
  }
  w() {
    return EmptyIterator_instance;
  }
  k1(fromIndex, toIndex) {
    if (fromIndex === 0 && toIndex === 0)
      return this;
    throw IndexOutOfBoundsException.f8('fromIndex: ' + fromIndex + ', toIndex: ' + toIndex);
  }
}
class MapWithDefault {}
class EmptyMap {
  constructor() {
    EmptyMap_instance = this;
    this.mb_1 = new Long(-888910638, 1920087921);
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
  nb(key) {
    return false;
  }
  n1(key) {
    if (!true)
      return false;
    return this.nb(key);
  }
  ob(key) {
    return null;
  }
  o1(key) {
    if (!true)
      return null;
    return this.ob(key);
  }
  p1() {
    return EmptySet_getInstance();
  }
}
class IntIterator {
  y() {
    return this.pb();
  }
}
class TransformingSequence$iterator$1 {
  constructor(this$0) {
    this.rb_1 = this$0;
    this.qb_1 = this$0.sb_1.w();
  }
  y() {
    return this.rb_1.tb_1(this.qb_1.y());
  }
  x() {
    return this.qb_1.x();
  }
}
class TransformingSequence {
  constructor(sequence, transformer) {
    this.sb_1 = sequence;
    this.tb_1 = transformer;
  }
  w() {
    return new TransformingSequence$iterator$1(this);
  }
}
class FilteringSequence$iterator$1 {
  constructor(this$0) {
    this.xb_1 = this$0;
    this.ub_1 = this$0.yb_1.w();
    this.vb_1 = -1;
    this.wb_1 = null;
  }
  y() {
    if (this.vb_1 === -1) {
      calcNext(this);
    }
    if (this.vb_1 === 0)
      throw NoSuchElementException.c3();
    var result = this.wb_1;
    this.wb_1 = null;
    this.vb_1 = -1;
    return result;
  }
  x() {
    if (this.vb_1 === -1) {
      calcNext(this);
    }
    return this.vb_1 === 1;
  }
}
class FilteringSequence {
  constructor(sequence, sendWhen, predicate) {
    sendWhen = sendWhen === VOID ? true : sendWhen;
    this.yb_1 = sequence;
    this.zb_1 = sendWhen;
    this.ac_1 = predicate;
  }
  w() {
    return new FilteringSequence$iterator$1(this);
  }
}
class GeneratorSequence$iterator$1 {
  constructor(this$0) {
    this.dc_1 = this$0;
    this.bc_1 = null;
    this.cc_1 = -2;
  }
  y() {
    if (this.cc_1 < 0) {
      calcNext_0(this);
    }
    if (this.cc_1 === 0)
      throw NoSuchElementException.c3();
    var tmp = this.bc_1;
    var result = !(tmp == null) ? tmp : THROW_CCE();
    this.cc_1 = -1;
    return result;
  }
  x() {
    if (this.cc_1 < 0) {
      calcNext_0(this);
    }
    return this.cc_1 === 1;
  }
}
class GeneratorSequence {
  constructor(getInitialValue, getNextValue) {
    this.ec_1 = getInitialValue;
    this.fc_1 = getNextValue;
  }
  w() {
    return new GeneratorSequence$iterator$1(this);
  }
}
class EmptySet {
  constructor() {
    EmptySet_instance = this;
    this.gc_1 = new Long(1993859828, 793161749);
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
  hc(element) {
    return false;
  }
  i1(element) {
    if (!false)
      return false;
    var tmp;
    if (false) {
      tmp = element;
    } else {
      tmp = THROW_CCE();
    }
    return this.hc(tmp);
  }
  ic(elements) {
    return elements.e1();
  }
  j1(elements) {
    return this.ic(elements);
  }
  w() {
    return EmptyIterator_instance;
  }
}
class NaturalOrderComparator {
  jc(a, b) {
    return compareTo(a, b);
  }
  compare(a, b) {
    var tmp = (!(a == null) ? isComparable(a) : false) ? a : THROW_CCE();
    return this.jc(tmp, (!(b == null) ? isComparable(b) : false) ? b : THROW_CCE());
  }
}
class Companion_7 {
  constructor() {
    Companion_instance_7 = this;
    this.kc_1 = new IntRange(1, 0);
  }
}
class IntProgression {
  constructor(start, endInclusive, step) {
    if (step === 0)
      throw IllegalArgumentException.o('Step must be non-zero.');
    if (step === -2147483648)
      throw IllegalArgumentException.o('Step must be greater than Int.MIN_VALUE to avoid overflow on negation.');
    this.lc_1 = start;
    this.mc_1 = getProgressionLastElement(start, endInclusive, step);
    this.nc_1 = step;
  }
  w() {
    return new IntProgressionIterator(this.lc_1, this.mc_1, this.nc_1);
  }
  e1() {
    return this.nc_1 > 0 ? this.lc_1 > this.mc_1 : this.lc_1 < this.mc_1;
  }
  equals(other) {
    var tmp;
    if (other instanceof IntProgression) {
      tmp = this.e1() && other.e1() || (this.lc_1 === other.lc_1 && this.mc_1 === other.mc_1 && this.nc_1 === other.nc_1);
    } else {
      tmp = false;
    }
    return tmp;
  }
  hashCode() {
    return this.e1() ? -1 : imul_0(31, imul_0(31, this.lc_1) + this.mc_1 | 0) + this.nc_1 | 0;
  }
  toString() {
    return this.nc_1 > 0 ? '' + this.lc_1 + '..' + this.mc_1 + ' step ' + this.nc_1 : '' + this.lc_1 + ' downTo ' + this.mc_1 + ' step ' + (-this.nc_1 | 0);
  }
}
class IntRange extends IntProgression {
  constructor(start, endInclusive) {
    Companion_getInstance_7();
    super(start, endInclusive, 1);
  }
  ba() {
    return this.lc_1;
  }
  ca() {
    return this.mc_1;
  }
  e1() {
    return this.lc_1 > this.mc_1;
  }
  equals(other) {
    var tmp;
    if (other instanceof IntRange) {
      tmp = this.e1() && other.e1() || (this.lc_1 === other.lc_1 && this.mc_1 === other.mc_1);
    } else {
      tmp = false;
    }
    return tmp;
  }
  hashCode() {
    return this.e1() ? -1 : imul_0(31, this.lc_1) + this.mc_1 | 0;
  }
  toString() {
    return '' + this.lc_1 + '..' + this.mc_1;
  }
}
class IntProgressionIterator extends IntIterator {
  constructor(first, last, step) {
    super();
    this.oc_1 = step;
    this.pc_1 = last;
    this.qc_1 = this.oc_1 > 0 ? first <= last : first >= last;
    this.rc_1 = this.qc_1 ? first : this.pc_1;
  }
  x() {
    return this.qc_1;
  }
  pb() {
    var value = this.rc_1;
    if (value === this.pc_1) {
      if (!this.qc_1)
        throw NoSuchElementException.c3();
      this.qc_1 = false;
    } else {
      this.rc_1 = this.rc_1 + this.oc_1 | 0;
    }
    return value;
  }
}
class Companion_8 {
  h1(rangeStart, rangeEnd, step) {
    return new IntProgression(rangeStart, rangeEnd, step);
  }
}
class Destructured {
  constructor(match) {
    this.tc_1 = match;
  }
}
class UnsafeLazyImpl {
  constructor(initializer) {
    this.uc_1 = initializer;
    this.vc_1 = UNINITIALIZED_VALUE_instance;
  }
  m1() {
    if (this.vc_1 === UNINITIALIZED_VALUE_instance) {
      this.vc_1 = ensureNotNull(this.uc_1)();
      this.uc_1 = null;
    }
    return this.vc_1;
  }
  wc() {
    return !(this.vc_1 === UNINITIALIZED_VALUE_instance);
  }
  toString() {
    return this.wc() ? toString_0(this.m1()) : 'Lazy value not initialized yet.';
  }
}
class UNINITIALIZED_VALUE {}
class Pair {
  constructor(first, second) {
    this.ib_1 = first;
    this.jb_1 = second;
  }
  toString() {
    return '(' + toString_0(this.ib_1) + ', ' + toString_0(this.jb_1) + ')';
  }
  kb() {
    return this.ib_1;
  }
  lb() {
    return this.jb_1;
  }
  hashCode() {
    var result = this.ib_1 == null ? 0 : hashCode_0(this.ib_1);
    result = imul_0(result, 31) + (this.jb_1 == null ? 0 : hashCode_0(this.jb_1)) | 0;
    return result;
  }
  equals(other) {
    if (this === other)
      return true;
    if (!(other instanceof Pair))
      return false;
    if (!equals(this.ib_1, other.ib_1))
      return false;
    if (!equals(this.jb_1, other.jb_1))
      return false;
    return true;
  }
}
class AddCalendar {
  constructor(yearOf, dateOf, dateLabel, weekdayName) {
    this.xc_1 = yearOf;
    this.yc_1 = dateOf;
    this.zc_1 = dateLabel;
    this.ad_1 = weekdayName;
  }
  bd(word) {
    var tmp0_elvis_lhs = get_dayMonth().t9(word);
    var tmp;
    if (tmp0_elvis_lhs == null) {
      return true;
    } else {
      tmp = tmp0_elvis_lhs;
    }
    var m = tmp;
    var tmp1_elvis_lhs = toIntOrNull(m.wa().b1(3));
    return !(this.yc_1(tmp1_elvis_lhs == null ? 2024 : tmp1_elvis_lhs, toInt(m.wa().b1(2)), toInt(m.wa().b1(1))) == null);
  }
  cd(word, today) {
    if (!get_dayMonth().o9(word))
      return cap(word);
    var day = today + this.dd(word, today) | 0;
    var year = this.xc_1(day);
    return this.zc_1(day) + (!(year === this.xc_1(today)) ? ' ' + year : '');
  }
  dd(word, today) {
    // Inline function 'kotlin.text.lowercase' call
    // Inline function 'kotlin.js.asDynamic' call
    // Inline function 'kotlin.text.trim' call
    var this_0 = word.toLowerCase();
    var tmp0 = toString_1(trim(isCharSequence(this_0) ? this_0 : THROW_CCE()));
    // Inline function 'kotlin.text.replace' call
    var w = get_spaces().v9(tmp0, ' ');
    if (w === 'today' || w === 'tonight' || w === 'oggi' || w === 'stasera' || w === 'stanotte')
      return 0;
    else if (w === 'tomorrow' || w === 'domani')
      return 1;
    else if (w === 'dopodomani')
      return 2;
    else if (w === 'next week' || contains_0(w, 'settimana'))
      return 7;
    var tmp0_safe_receiver = get_dayMonth().t9(w);
    if (tmp0_safe_receiver == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      var day = toInt(tmp0_safe_receiver.wa().b1(1));
      var month = toInt(tmp0_safe_receiver.wa().b1(2));
      var tmp0_safe_receiver_0 = toIntOrNull(tmp0_safe_receiver.wa().b1(3));
      if (tmp0_safe_receiver_0 == null)
        null;
      else {
        // Inline function 'kotlin.let' call
        var tmp0_elvis_lhs = this.yc_1(tmp0_safe_receiver_0, month, day);
        return (tmp0_elvis_lhs == null ? today : tmp0_elvis_lhs) - today | 0;
      }
      var year = this.xc_1(today);
      var inductionVariable = year;
      var last = year + 4 | 0;
      if (inductionVariable <= last)
        $l$loop: do {
          var at = inductionVariable;
          inductionVariable = inductionVariable + 1 | 0;
          var tmp1_elvis_lhs = this.yc_1(at, month, day);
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
    var next = get_nextWord().q9(w);
    var tmp_0;
    if (next == null) {
      tmp_0 = w;
    } else {
      // Inline function 'kotlin.text.removeRange' call
      var range = next.x9();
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
    this.ed_1 = morning;
    this.fd_1 = afternoon;
    this.gd_1 = evening;
  }
  hd(part) {
    var tmp;
    switch (part.r1_1) {
      case 0:
        tmp = this.ed_1;
        break;
      case 1:
        tmp = this.fd_1;
        break;
      case 2:
        tmp = this.gd_1;
        break;
      default:
        noWhenBranchMatchedException();
        break;
    }
    return tmp;
  }
  toString() {
    return 'DayParts(morning=' + this.ed_1 + ', afternoon=' + this.fd_1 + ', evening=' + this.gd_1 + ')';
  }
  hashCode() {
    var result = this.ed_1;
    result = imul_0(result, 31) + this.fd_1 | 0;
    result = imul_0(result, 31) + this.gd_1 | 0;
    return result;
  }
  equals(other) {
    if (this === other)
      return true;
    if (!(other instanceof DayParts))
      return false;
    if (!(this.ed_1 === other.ed_1))
      return false;
    if (!(this.fd_1 === other.fd_1))
      return false;
    if (!(this.gd_1 === other.gd_1))
      return false;
    return true;
  }
}
class ParsedRecurrence {
  constructor(rule, range, weekday) {
    weekday = weekday === VOID ? null : weekday;
    this.id_1 = rule;
    this.jd_1 = range;
    this.kd_1 = weekday;
  }
  ld(today, calendar) {
    var tmp0_safe_receiver = this.kd_1;
    var tmp;
    if (tmp0_safe_receiver == null) {
      tmp = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp = today + calendar.dd(tmp0_safe_receiver, today) | 0;
    }
    var tmp1_elvis_lhs = tmp;
    return tmp1_elvis_lhs == null ? this.id_1.qd(today) : tmp1_elvis_lhs;
  }
  toString() {
    return 'ParsedRecurrence(rule=' + this.id_1.toString() + ', range=' + this.jd_1.toString() + ', weekday=' + this.kd_1 + ')';
  }
  hashCode() {
    var result = this.id_1.hashCode();
    result = imul_0(result, 31) + this.jd_1.hashCode() | 0;
    result = imul_0(result, 31) + (this.kd_1 == null ? 0 : getStringHashCode(this.kd_1)) | 0;
    return result;
  }
  equals(other) {
    if (this === other)
      return true;
    if (!(other instanceof ParsedRecurrence))
      return false;
    if (!this.id_1.equals(other.id_1))
      return false;
    if (!this.jd_1.equals(other.jd_1))
      return false;
    if (!(this.kd_1 == other.kd_1))
      return false;
    return true;
  }
}
class Before {
  constructor(minutes) {
    this.rd_1 = minutes;
  }
  toString() {
    return 'Before(minutes=' + this.rd_1 + ')';
  }
  hashCode() {
    return this.rd_1;
  }
  equals(other) {
    if (this === other)
      return true;
    if (!(other instanceof Before))
      return false;
    if (!(this.rd_1 === other.rd_1))
      return false;
    return true;
  }
}
class At {
  constructor(time) {
    this.sd_1 = time;
  }
  toString() {
    return 'At(time=' + this.sd_1 + ')';
  }
  hashCode() {
    return getNumberHashCode(this.sd_1);
  }
  equals(other) {
    if (this === other)
      return true;
    if (!(other instanceof At))
      return false;
    if (!equals(this.sd_1, other.sd_1))
      return false;
    return true;
  }
}
class TaskMark extends Enum {}
class Companion_9 {
  constructor() {
    Companion_instance_9 = this;
    this.dg_1 = 'mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?';
    this.eg_1 = 'luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica';
    this.fg_1 = 'today|tonight|tomorrow|next week|next\\s+(?:mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?)|(?:il\\s+|la\\s+)?prossim[oa]\\s+(?:luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica)|(?:luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica)\\s+prossim[oa]|mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?|oggi|stasera|stanotte|dopodomani|domani|(?:la\\s+)?prossima\\s+settimana|settimana\\s+prossima|luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica';
    this.gg_1 = '(?<![\\p{L}\\p{N}])';
    this.hg_1 = '(?![\\p{L}\\p{N}])';
    this.ig_1 = 'mattina|pomeriggio|sera|notte';
    this.jg_1 = 'morning|afternoon|evening|mattina|pomeriggio|sera';
    this.kg_1 = '(?:[01]?\\d|2[0-3])';
    this.lg_1 = '[0-5]\\d';
    this.mg_1 = '(?:1[0-2]|0?[1-9])(?::[0-5]\\d)?\\s?(?:am|pm)|(?:[01]?\\d|2[0-3]):[0-5]\\d';
    this.ng_1 = '(?:at\\s+)?((?:1[0-2]|0?[1-9])(?::[0-5]\\d)?\\s?(?:am|pm)|(?:[01]?\\d|2[0-3]):[0-5]\\d)|(?:alle|le|ore)(?:\\s+ore)?\\s+([01]?\\d|2[0-3])(?:[:.]([0-5]\\d))?(?:\\s+(?:di|del|della)\\s+(mattina|pomeriggio|sera|notte))?';
    this.og_1 = mapOf([to(1, 'Urgent'), to(2, 'High'), to(3, 'Medium'), to(4, 'None')]);
    this.pg_1 = '(?<![\\p{L}\\p{N}&])&([\\p{L}\\p{N}][\\p{L}\\p{N}_-]*)(?![\\p{L}\\p{N}_-]*;)';
    this.qg_1 = Regex.n9('(?<!\\S);(\\d+\\s?(?:min|m|h|d)\\b|(?:(?:today|tonight|tomorrow|next week|next\\s+(?:mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?)|(?:il\\s+|la\\s+)?prossim[oa]\\s+(?:luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica)|(?:luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica)\\s+prossim[oa]|mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?|oggi|stasera|stanotte|dopodomani|domani|(?:la\\s+)?prossima\\s+settimana|settimana\\s+prossima|luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica|(?<![\\p{N}/])\\d{1,2}/\\d{1,2}(?:/\\d{4})?(?![\\p{N}/]))(?:\\s+(?:morning|afternoon|evening|night|mattina|pomeriggio|sera|notte))?(?:\\s+(?:(?:at|alle(?:\\s+ore)?|ore)\\s+)?\\d{1,2}(?:[:.]\\d{2})?\\s?(?:am|pm)?)?|(?:morning|afternoon|evening|night|mattina|pomeriggio|sera|notte)(?:\\s+(?:(?:at|alle(?:\\s+ore)?|ore)\\s+)?\\d{1,2}(?:[:.]\\d{2})?\\s?(?:am|pm)?)?|(?:(?:at|alle(?:\\s+ore)?|ore)\\s+)?\\d{1,2}(?:[:.]\\d{2})?\\s?(?:am|pm)?)(?![\\p{L}\\p{N}:]))');
    this.rg_1 = Regex.n9('(?<![\\p{L}\\p{N}])(?:by|due|deadline|entro(?:\\s+(?:il|la|lo))?|scadenza)\\s+(?:(today|tonight|tomorrow|next week|next\\s+(?:mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?)|(?:il\\s+|la\\s+)?prossim[oa]\\s+(?:luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica)|(?:luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica)\\s+prossim[oa]|mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?|oggi|stasera|stanotte|dopodomani|domani|(?:la\\s+)?prossima\\s+settimana|settimana\\s+prossima|luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica|(?<![\\p{N}/])\\d{1,2}/\\d{1,2}(?:/\\d{4})?(?![\\p{N}/]))(?:\\s+(morning|afternoon|evening|mattina|pomeriggio|sera))?(?:\\s+(?:(?:at\\s+)?((?:1[0-2]|0?[1-9])(?::[0-5]\\d)?\\s?(?:am|pm)|(?:[01]?\\d|2[0-3]):[0-5]\\d)|(?:alle|le|ore)(?:\\s+ore)?\\s+([01]?\\d|2[0-3])(?:[:.]([0-5]\\d))?(?:\\s+(?:di|del|della)\\s+(mattina|pomeriggio|sera|notte))?))?|(?:at\\s+)?((?:1[0-2]|0?[1-9])(?::[0-5]\\d)?\\s?(?:am|pm)|(?:[01]?\\d|2[0-3]):[0-5]\\d)|(?:alle|le|ore)(?:\\s+ore)?\\s+([01]?\\d|2[0-3])(?:[:.]([0-5]\\d))?(?:\\s+(?:di|del|della)\\s+(mattina|pomeriggio|sera|notte))?)(?![\\p{L}\\p{N}])');
    this.sg_1 = Regex.n9('(?<![\\p{L}\\p{N}])(today|tonight|tomorrow|next week|next\\s+(?:mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?)|(?:il\\s+|la\\s+)?prossim[oa]\\s+(?:luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica)|(?:luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica)\\s+prossim[oa]|mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?|oggi|stasera|stanotte|dopodomani|domani|(?:la\\s+)?prossima\\s+settimana|settimana\\s+prossima|luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica|(?<![\\p{N}/])\\d{1,2}/\\d{1,2}(?:/\\d{4})?(?![\\p{N}/]))(?![\\p{L}\\p{N}])');
    this.tg_1 = Regex.n9('(?<![\\p{L}\\p{N}])(?:by|due|deadline|entro(?:\\s+(?:il|la|lo))?|scadenza)\\s+$');
    this.ug_1 = Regex.n9('\\s+(morning|afternoon|evening|mattina|pomeriggio|sera)(?![\\p{L}\\p{N}])');
    this.vg_1 = Regex.n9('(?<![\\p{L}\\p{N}])(?:(?:this|questa|questo)\\s+(morning|afternoon|evening|mattina|pomeriggio|sera)|(stamattina|stamani))(?![\\p{L}\\p{N}])');
    this.wg_1 = Regex.n9('\\b(?<!:)((?:1[0-2]|0?[1-9])(?::[0-5]\\d)?\\s?(?:am|pm)|(?:[01]?\\d|2[0-3]):[0-5]\\d)\\b');
    this.xg_1 = Regex.n9('(?<![\\p{L}\\p{N}])(?:alle(?:\\s+ore)?|ore)\\s+(\\d{1,2})(?:[:.](\\d{2}))?(?:\\s+(?:di|del|della)\\s+(mattina|pomeriggio|sera|notte))?(?![\\p{L}\\p{N}])');
    this.yg_1 = Regex.n9('(?<!\\S)(!{1,3})(?!\\S)');
    this.zg_1 = Regex.n9('(?<![\\p{L}\\p{N}&])&([\\p{L}\\p{N}][\\p{L}\\p{N}_-]*)(?![\\p{L}\\p{N}_-]*;)');
    this.ah_1 = Regex.n9('#([\\w-]+)');
    this.bh_1 = Regex.n9('(?<!\\S)@([\\p{L}\\p{N}_]+)');
    this.ch_1 = Regex.m9("\\bat\\s+(?!\\d|today|tomorrow|tonight)(?:the\\s+)?(?!(?:the|a|an|at|in|on|by|to)\\b)([a-z][\\w'-]*)", RegexOption_IGNORE_CASE_getInstance());
    this.dh_1 = Regex.n9('(?<![\\p{L}\\p{N}])(?:starting|from|a partire da|da)\\s+$');
    this.eh_1 = Regex.n9('\\bat\\s+$');
    this.fh_1 = Regex.n9('\\s+');
  }
}
class sam$kotlin_Comparator$0_0 {
  constructor(function_0) {
    this.gh_1 = function_0;
  }
  za(a, b) {
    return this.gh_1(a, b);
  }
  compare(a, b) {
    return this.za(a, b);
  }
  a2() {
    return this.gh_1;
  }
  equals(other) {
    var tmp;
    if (!(other == null) ? isInterface(other, Comparator) : false) {
      var tmp_0;
      if (!(other == null) ? isInterface(other, FunctionAdapter) : false) {
        tmp_0 = equals(this.a2(), other.a2());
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
    return hashCode_0(this.a2());
  }
}
class TaskParse {
  constructor(src, places, now, calendar, dayParts) {
    Companion_getInstance_9();
    places = places === VOID ? emptyList() : places;
    this.td_1 = src;
    this.ud_1 = calendar;
    this.vd_1 = dayParts;
    this.wd_1 = dayOfMoment(now);
    this.xd_1 = findDuration(this.td_1);
    var tmp = this;
    var tmp0_safe_receiver = this.xd_1;
    tmp.yd_1 = tmp0_safe_receiver == null ? null : tmp0_safe_receiver.ib_1;
    var tmp_0 = this;
    var tmp0_safe_receiver_0 = this.xd_1;
    tmp_0.zd_1 = tmp0_safe_receiver_0 == null ? null : tmp0_safe_receiver_0.jb_1;
    var tmp_1 = this;
    // Inline function 'kotlin.text.lowercase' call
    // Inline function 'kotlin.js.asDynamic' call
    // Inline function 'kotlin.let' call
    var l = this.td_1.toLowerCase();
    var tmp0_safe_receiver_1 = this.zd_1;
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
    tmp_1.ae_1 = tmp1_elvis_lhs == null ? l : tmp1_elvis_lhs;
    this.be_1 = parseRecurrence(this.td_1);
    var tmp_3 = this;
    var tmp0_safe_receiver_2 = this.be_1;
    tmp_3.ce_1 = tmp0_safe_receiver_2 == null ? null : tmp0_safe_receiver_2.id_1;
    var tmp_4 = this;
    var tmp0_safe_receiver_3 = this.be_1;
    var tmp_5;
    if (tmp0_safe_receiver_3 == null) {
      tmp_5 = null;
    } else {
      // Inline function 'kotlin.let' call
      var tmp0 = this.ae_1;
      var tmp2 = tmp0_safe_receiver_3.jd_1;
      // Inline function 'kotlin.text.replaceRange' call
      var replacement_0 = repeat(' ', count(tmp0_safe_receiver_3.jd_1));
      tmp_5 = toString_1(replaceRange(isCharSequence(tmp0) ? tmp0 : THROW_CCE(), tmp2, replacement_0));
    }
    var tmp1_elvis_lhs_0 = tmp_5;
    tmp_4.de_1 = tmp1_elvis_lhs_0 == null ? this.ae_1 : tmp1_elvis_lhs_0;
    var tmp_6 = this;
    var tmp_7 = Companion_getInstance_9().qg_1.s9(this.de_1);
    tmp_6.ee_1 = toList_0(mapNotNull(tmp_7, TaskParse$validReminders$lambda(now, this)));
    var tmp_8 = this;
    // Inline function 'kotlin.collections.map' call
    var this_0 = this.ee_1;
    // Inline function 'kotlin.collections.mapTo' call
    var destination = ArrayList.a1(collectionSizeOrDefault(this_0, 10));
    var _iterator__ex2g4s = this_0.w();
    while (_iterator__ex2g4s.x()) {
      var item = _iterator__ex2g4s.y();
      var tmp$ret$12 = item.ib_1;
      destination.v(tmp$ret$12);
    }
    tmp_8.fe_1 = destination;
    var tmp_9 = this;
    var tmp0_0 = this.fe_1;
    // Inline function 'kotlin.collections.fold' call
    var accumulator = this.de_1;
    var _iterator__ex2g4s_0 = tmp0_0.w();
    while (_iterator__ex2g4s_0.x()) {
      var element = _iterator__ex2g4s_0.y();
      var tmp0_1 = accumulator;
      var tmp2_0 = element.x9();
      // Inline function 'kotlin.text.replaceRange' call
      var replacement_1 = repeat(' ', element.m1().length);
      accumulator = toString_1(replaceRange(isCharSequence(tmp0_1) ? tmp0_1 : THROW_CCE(), tmp2_0, replacement_1));
    }
    tmp_9.ge_1 = accumulator;
    var tmp_10 = this;
    var tmp0_2 = Companion_getInstance_9().rg_1.s9(this.ge_1);
    var tmp$ret$16;
    $l$block: {
      // Inline function 'kotlin.sequences.firstOrNull' call
      var _iterator__ex2g4s_1 = tmp0_2.w();
      while (_iterator__ex2g4s_1.x()) {
        var element_0 = _iterator__ex2g4s_1.y();
        if (this.ud_1.bd(element_0.wa().b1(1))) {
          tmp$ret$16 = element_0;
          break $l$block;
        }
      }
      tmp$ret$16 = null;
    }
    tmp_10.he_1 = tmp$ret$16;
    var tmp_11 = this;
    var tmp0_safe_receiver_4 = this.he_1;
    var tmp1_safe_receiver = tmp0_safe_receiver_4 == null ? null : tmp0_safe_receiver_4.wa();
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
        tmp_13 = tmp1_safe_receiver.k1(3, 7);
      } else {
        tmp_13 = tmp1_safe_receiver.k1(7, 11);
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
            tmp_20 = hhmm(this.vd_1.hd(part));
          }
          tmp_14 = tmp_20;
        }
      }
      tmp_12 = tmp_14;
    }
    tmp_11.ie_1 = tmp_12;
    var tmp_21 = this;
    var tmp0_safe_receiver_5 = this.he_1;
    var tmp_22;
    if (tmp0_safe_receiver_5 == null) {
      tmp_22 = null;
    } else {
      // Inline function 'kotlin.let' call
      var tmp0_3 = this.ge_1;
      var tmp2_1 = tmp0_safe_receiver_5.x9();
      // Inline function 'kotlin.text.replaceRange' call
      var replacement_2 = repeat(' ', tmp0_safe_receiver_5.m1().length);
      tmp_22 = toString_1(replaceRange(isCharSequence(tmp0_3) ? tmp0_3 : THROW_CCE(), tmp2_1, replacement_2));
    }
    var tmp1_elvis_lhs_2 = tmp_22;
    tmp_21.je_1 = tmp1_elvis_lhs_2 == null ? this.ge_1 : tmp1_elvis_lhs_2;
    var tmp_23 = this;
    var tmp0_4 = Companion_getInstance_9().sg_1.s9(this.je_1);
    var tmp$ret$33;
    $l$block_0: {
      // Inline function 'kotlin.sequences.firstOrNull' call
      var _iterator__ex2g4s_2 = tmp0_4.w();
      while (_iterator__ex2g4s_2.x()) {
        var element_1 = _iterator__ex2g4s_2.y();
        if (this.ud_1.bd(element_1.wa().b1(1)) && !Companion_getInstance_9().tg_1.p9(take_0(this.je_1, element_1.x9().lc_1))) {
          tmp$ret$33 = element_1;
          break $l$block_0;
        }
      }
      tmp$ret$33 = null;
    }
    tmp_23.ke_1 = tmp$ret$33;
    var tmp_24 = this;
    // Inline function 'kotlin.run' call
    var tmp0_safe_receiver_6 = this.ke_1;
    var tmp_25;
    if (tmp0_safe_receiver_6 == null) {
      tmp_25 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_25 = Companion_getInstance_9().ug_1.u9(this.je_1, tmp0_safe_receiver_6.x9().mc_1 + 1 | 0);
    }
    var tmp1_elvis_lhs_3 = tmp_25;
    var tmp_26;
    if (tmp1_elvis_lhs_3 == null) {
      var tmp2_safe_receiver = this.be_1;
      var tmp_27;
      if (tmp2_safe_receiver == null) {
        tmp_27 = null;
      } else {
        // Inline function 'kotlin.let' call
        tmp_27 = Companion_getInstance_9().ug_1.u9(this.je_1, tmp2_safe_receiver.jd_1.mc_1 + 1 | 0);
      }
      tmp_26 = tmp_27;
    } else {
      tmp_26 = tmp1_elvis_lhs_3;
    }
    var tmp3_elvis_lhs = tmp_26;
    tmp_24.le_1 = tmp3_elvis_lhs == null ? this.ke_1 == null ? Companion_getInstance_9().vg_1.q9(this.je_1) : null : tmp3_elvis_lhs;
    var tmp_28 = this;
    var tmp0_safe_receiver_7 = this.le_1;
    var tmp_29;
    if (tmp0_safe_receiver_7 == null) {
      tmp_29 = null;
    } else {
      // Inline function 'kotlin.let' call
      var tmp0_elvis_lhs_0 = dayPartOf(tmp0_safe_receiver_7.wa().b1(1));
      tmp_29 = tmp0_elvis_lhs_0 == null ? dayPartOf(getOrNull(tmp0_safe_receiver_7.wa(), 2)) : tmp0_elvis_lhs_0;
    }
    var tmp1_elvis_lhs_4 = tmp_29;
    var tmp_30;
    if (tmp1_elvis_lhs_4 == null) {
      var tmp2_safe_receiver_0 = this.ke_1;
      var tmp3_safe_receiver = tmp2_safe_receiver_0 == null ? null : tmp2_safe_receiver_0.wa();
      tmp_30 = dayPartOf(tmp3_safe_receiver == null ? null : tmp3_safe_receiver.b1(1));
    } else {
      tmp_30 = tmp1_elvis_lhs_4;
    }
    tmp_28.me_1 = tmp_30;
    this.ne_1 = Companion_getInstance_9().wg_1.q9(this.je_1);
    this.oe_1 = Companion_getInstance_9().xg_1.q9(this.je_1);
    var tmp_31 = this;
    var tmp0_safe_receiver_8 = this.oe_1;
    var tmp_32;
    if (tmp0_safe_receiver_8 == null) {
      tmp_32 = null;
    } else {
      // Inline function 'kotlin.let' call
      var tmp_33 = toInt(tmp0_safe_receiver_8.wa().b1(1));
      var tmp_34 = toIntOrNull(tmp0_safe_receiver_8.wa().b1(2));
      // Inline function 'kotlin.text.ifEmpty' call
      var this_5 = tmp0_safe_receiver_8.wa().b1(3);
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
        var tmp1_safe_receiver_0 = this.me_1;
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
    tmp_31.pe_1 = tmp_32;
    this.qe_1 = (!(this.pe_1 == null) && (this.ne_1 == null || ensureNotNull(this.oe_1).x9().lc_1 <= this.ne_1.x9().lc_1));
    this.re_1 = this.qe_1 ? this.oe_1 : this.ne_1;
    this.se_1 = Companion_getInstance_9().yg_1.q9(this.ae_1);
    this.te_1 = Companion_getInstance_9().zg_1.q9(this.td_1);
    this.ue_1 = toList_0(Companion_getInstance_9().ah_1.s9(this.td_1));
    this.ve_1 = Companion_getInstance_9().bh_1.q9(this.td_1);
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
      var tmp0_safe_receiver_10 = Regex.m9("(?<![\\p{L}\\p{N}])(?:(?:at|in|a|al|alla|allo|presso)\\s+|all')(?:the\\s+)?(" + joinToString_0(tmp0_safe_receiver_9, '|', VOID, VOID, VOID, VOID, TaskParse$knownLoc$lambda_0) + ')(?![\\p{L}\\p{N}])', RegexOption_IGNORE_CASE_getInstance()).q9(this.td_1);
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
            if (equals_0(tmp$ret$65, tmp0_safe_receiver_10.wa().b1(1), true)) {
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
    tmp_38.we_1 = tmp_41;
    var tmp_43 = this;
    var tmp0_safe_receiver_11 = this.we_1;
    var tmp1_elvis_lhs_5 = tmp0_safe_receiver_11 == null ? null : tmp0_safe_receiver_11.ib_1;
    tmp_43.xe_1 = tmp1_elvis_lhs_5 == null ? Companion_getInstance_9().ch_1.q9(this.td_1) : tmp1_elvis_lhs_5;
    this.ye_1 = !(this.ke_1 == null) || !(this.re_1 == null) || !(this.ce_1 == null) || !(this.le_1 == null);
    var tmp_44 = this;
    var tmp0_safe_receiver_12 = this.ke_1;
    var tmp1_safe_receiver_1 = tmp0_safe_receiver_12 == null ? null : tmp0_safe_receiver_12.wa();
    tmp_44.ze_1 = tmp1_safe_receiver_1 == null ? null : tmp1_safe_receiver_1.b1(1);
    var tmp_45 = this;
    var tmp_46;
    if (this.qe_1) {
      tmp_46 = this.pe_1;
    } else {
      var tmp0_safe_receiver_13 = this.ne_1;
      var tmp1_safe_receiver_2 = tmp0_safe_receiver_13 == null ? null : tmp0_safe_receiver_13.wa();
      var tmp2_safe_receiver_1 = tmp1_safe_receiver_2 == null ? null : tmp1_safe_receiver_2.b1(1);
      var tmp_47;
      if (tmp2_safe_receiver_1 == null) {
        tmp_47 = null;
      } else {
        // Inline function 'kotlin.let' call
        tmp_47 = inPart(tmp2_safe_receiver_1, this.me_1);
      }
      tmp_46 = tmp_47;
    }
    var tmp3_elvis_lhs_0 = tmp_46;
    var tmp_48;
    if (tmp3_elvis_lhs_0 == null) {
      var tmp4_safe_receiver = this.me_1;
      var tmp_49;
      if (tmp4_safe_receiver == null) {
        tmp_49 = null;
      } else {
        // Inline function 'kotlin.let' call
        tmp_49 = hhmm(this.vd_1.hd(tmp4_safe_receiver));
      }
      tmp_48 = tmp_49;
    } else {
      tmp_48 = tmp3_elvis_lhs_0;
    }
    tmp_45.af_1 = tmp_48;
    var tmp_50 = this;
    var tmp0_safe_receiver_14 = this.be_1;
    var tmp1_safe_receiver_3 = tmp0_safe_receiver_14 == null ? null : tmp0_safe_receiver_14.ld(this.wd_1, this.ud_1);
    var tmp_51;
    if (tmp1_safe_receiver_3 == null) {
      tmp_51 = null;
    } else {
      // Inline function 'kotlin.takeIf' call
      var tmp_52;
      if (!(tmp1_safe_receiver_3 === this.wd_1)) {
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
      tmp_53 = this.ud_1.ad_1(tmp2_safe_receiver_2);
    }
    tmp_50.bf_1 = tmp_53;
    var tmp_54 = this;
    var tmp_55;
    if (this.ye_1) {
      var tmp0_safe_receiver_15 = this.ze_1;
      var tmp_56;
      if (tmp0_safe_receiver_15 == null) {
        tmp_56 = null;
      } else {
        // Inline function 'kotlin.let' call
        tmp_56 = this.ud_1.cd(tmp0_safe_receiver_15, this.wd_1);
      }
      var tmp1_elvis_lhs_6 = tmp_56;
      var tmp2_elvis_lhs = tmp1_elvis_lhs_6 == null ? this.bf_1 : tmp1_elvis_lhs_6;
      tmp_55 = joinToString_0(listOfNotNull([tmp2_elvis_lhs == null ? 'Today' : tmp2_elvis_lhs, this.af_1]), ' \xB7 ');
    } else {
      tmp_55 = '';
    }
    tmp_54.cf_1 = tmp_55;
    var tmp_57 = this;
    var tmp0_safe_receiver_16 = this.se_1;
    var tmp1_safe_receiver_4 = tmp0_safe_receiver_16 == null ? null : tmp0_safe_receiver_16.wa();
    var tmp2_safe_receiver_3 = tmp1_safe_receiver_4 == null ? null : tmp1_safe_receiver_4.b1(1);
    var tmp_58;
    if (tmp2_safe_receiver_3 == null) {
      tmp_58 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_58 = 4 - tmp2_safe_receiver_3.length | 0;
    }
    tmp_57.df_1 = tmp_58;
    var tmp_59 = this;
    var tmp0_safe_receiver_17 = this.df_1;
    var tmp_60;
    if (tmp0_safe_receiver_17 == null) {
      tmp_60 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_60 = prioLabel(tmp0_safe_receiver_17);
    }
    var tmp1_elvis_lhs_7 = tmp_60;
    tmp_59.ef_1 = tmp1_elvis_lhs_7 == null ? '' : tmp1_elvis_lhs_7;
    var tmp_61 = this;
    var tmp0_safe_receiver_18 = this.te_1;
    var tmp1_safe_receiver_5 = tmp0_safe_receiver_18 == null ? null : tmp0_safe_receiver_18.wa();
    tmp_61.ff_1 = tmp1_safe_receiver_5 == null ? null : tmp1_safe_receiver_5.b1(1);
    var tmp_62 = this;
    // Inline function 'kotlin.collections.map' call
    var this_8 = this.ue_1;
    // Inline function 'kotlin.collections.mapTo' call
    var destination_1 = ArrayList.a1(collectionSizeOrDefault(this_8, 10));
    var _iterator__ex2g4s_5 = this_8.w();
    while (_iterator__ex2g4s_5.x()) {
      var item_0 = _iterator__ex2g4s_5.y();
      var tmp$ret$82 = item_0.wa().b1(1);
      destination_1.v(tmp$ret$82);
    }
    tmp_62.gf_1 = capTags(destination_1);
    var tmp_63 = this;
    // Inline function 'kotlin.collections.map' call
    var this_9 = this.ue_1;
    // Inline function 'kotlin.collections.mapTo' call
    var destination_2 = ArrayList.a1(collectionSizeOrDefault(this_9, 10));
    var _iterator__ex2g4s_6 = this_9.w();
    while (_iterator__ex2g4s_6.x()) {
      var item_1 = _iterator__ex2g4s_6.y();
      var tmp$ret$85 = item_1.wa().b1(1);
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
    var set = HashSet.v5();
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
    tmp_63.hf_1 = list;
    this.if_1 = this.gf_1.e1() ? '' : '#' + this.gf_1.b1(0) + (this.gf_1.z() > 1 ? ' +' + (this.gf_1.z() - 1 | 0) : '');
    var tmp_64 = this;
    var tmp0_safe_receiver_19 = this.ve_1;
    var tmp1_safe_receiver_6 = tmp0_safe_receiver_19 == null ? null : tmp0_safe_receiver_19.wa();
    tmp_64.jf_1 = tmp1_safe_receiver_6 == null ? null : tmp1_safe_receiver_6.b1(1);
    var tmp_65 = this;
    var tmp0_safe_receiver_20 = this.jf_1;
    var tmp_66;
    if (tmp0_safe_receiver_20 == null) {
      tmp_66 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_66 = '@' + cap(tmp0_safe_receiver_20);
    }
    var tmp1_elvis_lhs_8 = tmp_66;
    tmp_65.kf_1 = tmp1_elvis_lhs_8 == null ? '' : tmp1_elvis_lhs_8;
    this.lf_1 = !(this.he_1 == null);
    var tmp_67 = this;
    var tmp0_safe_receiver_21 = this.he_1;
    var tmp1_safe_receiver_7 = tmp0_safe_receiver_21 == null ? null : tmp0_safe_receiver_21.wa();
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
    tmp_67.mf_1 = tmp_68;
    var tmp_70 = this;
    var tmp0_elvis_lhs_2 = this.mf_1;
    var tmp_71;
    if (tmp0_elvis_lhs_2 == null) {
      // Inline function 'kotlin.takeIf' call
      var this_10 = this.ze_1;
      var tmp_72;
      if (this.lf_1) {
        tmp_72 = this_10;
      } else {
        tmp_72 = null;
      }
      tmp_71 = tmp_72;
    } else {
      tmp_71 = tmp0_elvis_lhs_2;
    }
    tmp_70.nf_1 = tmp_71;
    var tmp_73 = this;
    var tmp_74;
    if (this.lf_1) {
      var tmp0_safe_receiver_22 = this.nf_1;
      var tmp1_elvis_lhs_9 = tmp0_safe_receiver_22 == null ? null : cap(tmp0_safe_receiver_22);
      tmp_74 = joinToString_0(listOfNotNull([tmp1_elvis_lhs_9 == null ? 'Today' : tmp1_elvis_lhs_9, this.ie_1]), ' \xB7 ');
    } else {
      tmp_74 = '';
    }
    tmp_73.of_1 = tmp_74;
    var tmp_75 = this;
    var tmp_76;
    if (this.lf_1) {
      var tmp0_safe_receiver_23 = this.nf_1;
      var tmp_77;
      if (tmp0_safe_receiver_23 == null) {
        tmp_77 = null;
      } else {
        // Inline function 'kotlin.let' call
        tmp_77 = this.ud_1.dd(tmp0_safe_receiver_23, this.wd_1);
      }
      var tmp1_elvis_lhs_10 = tmp_77;
      tmp_76 = this.wd_1 + (tmp1_elvis_lhs_10 == null ? 0 : tmp1_elvis_lhs_10) | 0;
    } else {
      tmp_76 = null;
    }
    tmp_75.pf_1 = tmp_76;
    var tmp_78 = this;
    // Inline function 'kotlin.collections.map' call
    var this_11 = this.ee_1;
    // Inline function 'kotlin.collections.mapTo' call
    var destination_4 = ArrayList.a1(collectionSizeOrDefault(this_11, 10));
    var _iterator__ex2g4s_9 = this_11.w();
    while (_iterator__ex2g4s_9.x()) {
      var item_2 = _iterator__ex2g4s_9.y();
      var tmp$ret$105 = item_2.jb_1;
      destination_4.v(tmp$ret$105);
    }
    tmp_78.qf_1 = destination_4;
    var tmp_79 = this;
    var tmp0_safe_receiver_24 = this.xe_1;
    var tmp1_safe_receiver_8 = tmp0_safe_receiver_24 == null ? null : tmp0_safe_receiver_24.wa();
    tmp_79.rf_1 = tmp1_safe_receiver_8 == null ? null : tmp1_safe_receiver_8.b1(1);
    var tmp_80 = this;
    var tmp0_safe_receiver_25 = this.we_1;
    var tmp1_elvis_lhs_11 = tmp0_safe_receiver_25 == null ? null : tmp0_safe_receiver_25.jb_1;
    var tmp_81;
    if (tmp1_elvis_lhs_11 == null) {
      var tmp2_safe_receiver_5 = this.rf_1;
      tmp_81 = tmp2_safe_receiver_5 == null ? null : cap(tmp2_safe_receiver_5);
    } else {
      tmp_81 = tmp1_elvis_lhs_11;
    }
    var tmp3_elvis_lhs_1 = tmp_81;
    tmp_80.sf_1 = tmp3_elvis_lhs_1 == null ? '' : tmp3_elvis_lhs_1;
    var tmp_82 = this;
    // Inline function 'kotlin.collections.buildList' call
    // Inline function 'kotlin.collections.buildListInternal' call
    // Inline function 'kotlin.apply' call
    var this_12 = ArrayList.u();
    if (this.ye_1) {
      this_12.v(this.cf_1);
    }
    var tmp0_safe_receiver_26 = this.yd_1;
    if (tmp0_safe_receiver_26 == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      this_12.v(durationLabel(tmp0_safe_receiver_26));
    }
    var tmp1_safe_receiver_9 = this.ce_1;
    if (tmp1_safe_receiver_9 == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      this_12.v(tmp1_safe_receiver_9.ih());
    }
    if (this.lf_1) {
      this_12.v('Deadline ' + this.of_1);
    }
    if (!(this.df_1 == null)) {
      this_12.v(this.ef_1);
    }
    if (!(this.ff_1 == null)) {
      this_12.v('&' + this.ff_1);
    }
    // Inline function 'kotlin.collections.isNotEmpty' call
    if (!this.gf_1.e1()) {
      this_12.v(this.if_1);
    }
    if (!(this.jf_1 == null)) {
      this_12.v(this.kf_1);
    }
    if (!(this.rf_1 == null)) {
      this_12.v(this.sf_1);
    }
    // Inline function 'kotlin.collections.forEach' call
    var _iterator__ex2g4s_10 = this.qf_1.w();
    while (_iterator__ex2g4s_10.x()) {
      var element_5 = _iterator__ex2g4s_10.y();
      // Inline function 'kotlin.text.replaceFirstChar' call
      var this_13 = reminderLabel(element_5, this.wd_1, this.ud_1);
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
    tmp_82.tf_1 = this_12.g4();
    var tmp_84 = this;
    var tmp0_safe_receiver_27 = this.ke_1;
    var tmp_85;
    if (tmp0_safe_receiver_27 == null) {
      tmp_85 = null;
    } else {
      // Inline function 'kotlin.let' call
      var before = this.be_1 == null ? null : Companion_getInstance_9().dh_1.q9(substring(this.ae_1, 0, tmp0_safe_receiver_27.x9().lc_1));
      var tmp1_safe_receiver_10 = before == null ? null : before.x9();
      var tmp2_elvis_lhs_0 = tmp1_safe_receiver_10 == null ? null : tmp1_safe_receiver_10.lc_1;
      tmp_85 = numberRangeToNumber(tmp2_elvis_lhs_0 == null ? tmp0_safe_receiver_27.x9().lc_1 : tmp2_elvis_lhs_0, tmp0_safe_receiver_27.x9().mc_1);
    }
    tmp_84.uf_1 = tmp_85;
    var tmp_86 = this;
    var tmp_87;
    if (this.qe_1) {
      var tmp0_safe_receiver_28 = this.oe_1;
      tmp_87 = tmp0_safe_receiver_28 == null ? null : tmp0_safe_receiver_28.x9();
    } else {
      var tmp1_safe_receiver_11 = this.re_1;
      var tmp_88;
      if (tmp1_safe_receiver_11 == null) {
        tmp_88 = null;
      } else {
        // Inline function 'kotlin.let' call
        var before_0 = Companion_getInstance_9().eh_1.q9(substring(this.ae_1, 0, tmp1_safe_receiver_11.x9().lc_1));
        var tmp1_safe_receiver_12 = before_0 == null ? null : before_0.x9();
        var tmp2_elvis_lhs_1 = tmp1_safe_receiver_12 == null ? null : tmp1_safe_receiver_12.lc_1;
        tmp_88 = numberRangeToNumber(tmp2_elvis_lhs_1 == null ? tmp1_safe_receiver_11.x9().lc_1 : tmp2_elvis_lhs_1, tmp1_safe_receiver_11.x9().mc_1);
      }
      tmp_87 = tmp_88;
    }
    tmp_86.vf_1 = tmp_87;
    var tmp_89 = this;
    tmp_89.wf_1 = lazy(TaskParse$marks$delegate$lambda(this));
    var tmp_90 = this;
    var tmp0_safe_receiver_29 = this.le_1;
    var tmp_91;
    if (tmp0_safe_receiver_29 == null) {
      tmp_91 = null;
    } else {
      // Inline function 'kotlin.let' call
      // Inline function 'kotlin.text.ifEmpty' call
      var this_15 = tmp0_safe_receiver_29.wa().b1(1);
      var tmp_92;
      // Inline function 'kotlin.text.isEmpty' call
      if (charSequenceLength(this_15) === 0) {
        tmp_92 = 'mattina';
      } else {
        tmp_92 = this_15;
      }
      tmp_91 = tmp_92;
    }
    tmp_90.xf_1 = tmp_91;
    var tmp_93 = this;
    var tmp0_safe_receiver_30 = this.le_1;
    var tmp_94;
    if (tmp0_safe_receiver_30 == null) {
      tmp_94 = null;
    } else {
      // Inline function 'kotlin.takeIf' call
      var tmp_95;
      if (!(this.be_1 == null) && tmp0_safe_receiver_30.x9().lc_1 === (this.be_1.jd_1.mc_1 + 1 | 0)) {
        tmp_95 = tmp0_safe_receiver_30;
      } else {
        tmp_95 = null;
      }
      tmp_94 = tmp_95;
    }
    tmp_93.yf_1 = tmp_94;
    var tmp_96 = this;
    var tmp0_safe_receiver_31 = this.be_1;
    var tmp_97 = tmp0_safe_receiver_31 == null ? null : tmp0_safe_receiver_31.jd_1;
    var tmp1_safe_receiver_13 = this.he_1;
    var tmp_98 = tmp1_safe_receiver_13 == null ? null : tmp1_safe_receiver_13.x9();
    var tmp2_safe_receiver_6 = this.le_1;
    var tmp_99 = tmp2_safe_receiver_6 == null ? null : tmp2_safe_receiver_6.x9();
    var tmp3_safe_receiver_0 = this.se_1;
    var tmp_100 = tmp3_safe_receiver_0 == null ? null : tmp3_safe_receiver_0.x9();
    var tmp4_safe_receiver_0 = this.ve_1;
    var tmp_101 = tmp4_safe_receiver_0 == null ? null : tmp4_safe_receiver_0.x9();
    var tmp5_safe_receiver = this.xe_1;
    var tmp_102 = tmp5_safe_receiver == null ? null : tmp5_safe_receiver.x9();
    var tmp6_safe_receiver = this.te_1;
    var tmp_103 = listOf_0([tmp_97, tmp_98, this.uf_1, tmp_99, this.vf_1, tmp_100, tmp_101, tmp_102, tmp6_safe_receiver == null ? null : tmp6_safe_receiver.x9(), this.zd_1]);
    // Inline function 'kotlin.collections.map' call
    var this_16 = this.ue_1;
    // Inline function 'kotlin.collections.mapTo' call
    var destination_5 = ArrayList.a1(collectionSizeOrDefault(this_16, 10));
    var _iterator__ex2g4s_11 = this_16.w();
    while (_iterator__ex2g4s_11.x()) {
      var item_3 = _iterator__ex2g4s_11.y();
      var tmp$ret$136 = item_3.x9();
      destination_5.v(tmp$ret$136);
    }
    var tmp_104 = plus(tmp_103, destination_5);
    // Inline function 'kotlin.collections.map' call
    var this_17 = this.fe_1;
    // Inline function 'kotlin.collections.mapTo' call
    var destination_6 = ArrayList.a1(collectionSizeOrDefault(this_17, 10));
    var _iterator__ex2g4s_12 = this_17.w();
    while (_iterator__ex2g4s_12.x()) {
      var item_4 = _iterator__ex2g4s_12.y();
      var tmp$ret$139 = item_4.x9();
      destination_6.v(tmp$ret$139);
    }
    tmp_96.zf_1 = cap(trimEnd(without(this, plus(tmp_104, destination_6)), charArrayOf([_Char___init__impl__6a9atx(44), _Char___init__impl__6a9atx(46), _Char___init__impl__6a9atx(59)])));
    var tmp_105 = this;
    // Inline function 'kotlin.text.ifBlank' call
    var this_18 = this.zf_1;
    var tmp_106;
    if (isBlank(this_18)) {
      tmp_106 = 'Untitled task';
    } else {
      tmp_106 = this_18;
    }
    tmp_105.ag_1 = tmp_106;
    var tmp_107 = this;
    var tmp0_safe_receiver_32 = this.ze_1;
    var tmp_108;
    if (tmp0_safe_receiver_32 == null) {
      tmp_108 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_108 = this.wd_1 + this.ud_1.dd(tmp0_safe_receiver_32, this.wd_1) | 0;
    }
    var tmp1_elvis_lhs_12 = tmp_108;
    var tmp_109;
    if (tmp1_elvis_lhs_12 == null) {
      var tmp2_safe_receiver_7 = this.be_1;
      tmp_109 = tmp2_safe_receiver_7 == null ? null : tmp2_safe_receiver_7.ld(this.wd_1, this.ud_1);
    } else {
      tmp_109 = tmp1_elvis_lhs_12;
    }
    var tmp3_elvis_lhs_2 = tmp_109;
    var tmp_110;
    if (tmp3_elvis_lhs_2 == null) {
      var tmp_111;
      if (this.af_1 == null) {
        tmp_111 = null;
      } else {
        // Inline function 'kotlin.let' call
        tmp_111 = this.wd_1;
      }
      tmp_110 = tmp_111;
    } else {
      tmp_110 = tmp3_elvis_lhs_2;
    }
    tmp_107.bg_1 = tmp_110;
    this.cg_1 = this.jf_1 == null ? '' : equals_0(this.jf_1, 'me', true) || equals_0(this.jf_1, 'io', true) ? 'me' : cap(this.jf_1);
  }
  hh() {
    var tmp0 = this.wf_1;
    var tmp = KProperty1;
    // Inline function 'kotlin.getValue' call
    getPropertyCallableRef('marks', 1, tmp, TaskParse$_get_marks_$ref_t3bun0(), null);
    return tmp0.m1();
  }
  jh(word) {
    var tmp0_safe_receiver = this.le_1;
    var tmp = without(this, listOf_0([this.uf_1, tmp0_safe_receiver == null ? null : tmp0_safe_receiver.x9()]));
    var tmp_0;
    if (word == null) {
      tmp_0 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_0 = joinToString_0(listOfNotNull([word, this.xf_1]), ' ');
    }
    return append(this, tmp, tmp_0);
  }
  kh(t) {
    var tmp0_safe_receiver = this.le_1;
    var tmp = without(this, listOf_0([this.vf_1, tmp0_safe_receiver == null ? null : tmp0_safe_receiver.x9()]));
    var tmp_0;
    if (t == null) {
      tmp_0 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_0 = 'at ' + t;
    }
    return append(this, tmp, tmp_0);
  }
  lh() {
    var tmp0_safe_receiver = this.le_1;
    return without(this, listOf_0([this.uf_1, this.vf_1, tmp0_safe_receiver == null ? null : tmp0_safe_receiver.x9()]));
  }
  mh(p) {
    var tmp0_safe_receiver = this.se_1;
    var tmp = without(this, listOf(tmp0_safe_receiver == null ? null : tmp0_safe_receiver.x9()));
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
  nh(d) {
    var tmp = without(this, listOf(this.zd_1));
    var tmp_0;
    if (d == null) {
      tmp_0 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_0 = '~' + durationToken(d);
    }
    return append(this, tmp, tmp_0);
  }
  oh(slug) {
    var tmp0_safe_receiver = this.te_1;
    var tmp = without(this, listOf(tmp0_safe_receiver == null ? null : tmp0_safe_receiver.x9()));
    var tmp_0;
    if (slug == null) {
      tmp_0 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_0 = '&' + slug;
    }
    return append(this, tmp, tmp_0);
  }
  ph() {
    return this.ie_1;
  }
  qh(day, time) {
    var tmp0_safe_receiver = this.he_1;
    return append(this, without(this, listOf(tmp0_safe_receiver == null ? null : tmp0_safe_receiver.x9())), day == null && time == null ? null : joinToString_0(listOfNotNull(['by', day, time]), ' '));
  }
  rh(token) {
    // Inline function 'kotlin.collections.map' call
    var this_0 = this.fe_1;
    // Inline function 'kotlin.collections.mapTo' call
    var destination = ArrayList.a1(collectionSizeOrDefault(this_0, 10));
    var _iterator__ex2g4s = this_0.w();
    while (_iterator__ex2g4s.x()) {
      var item = _iterator__ex2g4s.y();
      var tmp$ret$2 = item.x9();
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
  sh(phrase) {
    var tmp0_safe_receiver = this.be_1;
    var tmp = tmp0_safe_receiver == null ? null : tmp0_safe_receiver.jd_1;
    var tmp1_safe_receiver = this.yf_1;
    var tmp_0 = without(this, listOf_0([tmp, tmp1_safe_receiver == null ? null : tmp1_safe_receiver.x9()]));
    var tmp_1;
    if (phrase == null) {
      tmp_1 = null;
    } else {
      // Inline function 'kotlin.let' call
      var tmp_2;
      if (this.yf_1 == null) {
        tmp_2 = null;
      } else {
        // Inline function 'kotlin.let' call
        tmp_2 = this.xf_1;
      }
      tmp_1 = joinToString_0(listOfNotNull([phrase, tmp_2]), ' ');
    }
    return append(this, tmp_0, tmp_1);
  }
  th(tag) {
    var tmp = without(this, emptyList());
    // Inline function 'kotlin.takeIf' call
    var this_0 = '#' + tag;
    var tmp_0;
    var tmp0 = this.ue_1;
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
        if (equals_0(element.wa().b1(1), tag, true)) {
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
  uh(tag) {
    // Inline function 'kotlin.collections.filter' call
    var tmp0 = this.ue_1;
    // Inline function 'kotlin.collections.filterTo' call
    var destination = ArrayList.u();
    var _iterator__ex2g4s = tmp0.w();
    while (_iterator__ex2g4s.x()) {
      var element = _iterator__ex2g4s.y();
      if (equals_0(element.wa().b1(1), tag, true)) {
        destination.v(element);
      }
    }
    // Inline function 'kotlin.collections.map' call
    // Inline function 'kotlin.collections.mapTo' call
    var destination_0 = ArrayList.a1(collectionSizeOrDefault(destination, 10));
    var _iterator__ex2g4s_0 = destination.w();
    while (_iterator__ex2g4s_0.x()) {
      var item = _iterator__ex2g4s_0.y();
      var tmp$ret$5 = item.x9();
      destination_0.v(tmp$ret$5);
    }
    return without(this, destination_0);
  }
  vh(mention) {
    var tmp0_safe_receiver = this.ve_1;
    var tmp = without(this, listOf(tmp0_safe_receiver == null ? null : tmp0_safe_receiver.x9()));
    var tmp_0;
    if (mention == null) {
      tmp_0 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_0 = '@' + mention;
    }
    return append(this, tmp, tmp_0);
  }
  wh(place) {
    var tmp0_safe_receiver = this.xe_1;
    var tmp = without(this, listOf(tmp0_safe_receiver == null ? null : tmp0_safe_receiver.x9()));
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
class HabitProgress {
  constructor(total, streak, best, lastCompleted, lastScheduled) {
    total = total === VOID ? 0 : total;
    streak = streak === VOID ? 0 : streak;
    best = best === VOID ? 0 : best;
    lastCompleted = lastCompleted === VOID ? null : lastCompleted;
    lastScheduled = lastScheduled === VOID ? null : lastScheduled;
    this.xh_1 = total;
    this.yh_1 = streak;
    this.zh_1 = best;
    this.ai_1 = lastCompleted;
    this.bi_1 = lastScheduled;
  }
  toString() {
    return 'HabitProgress(total=' + this.xh_1 + ', streak=' + this.yh_1 + ', best=' + this.zh_1 + ', lastCompleted=' + this.ai_1 + ', lastScheduled=' + this.bi_1 + ')';
  }
  hashCode() {
    var result = this.xh_1;
    result = imul_0(result, 31) + this.yh_1 | 0;
    result = imul_0(result, 31) + this.zh_1 | 0;
    result = imul_0(result, 31) + (this.ai_1 == null ? 0 : this.ai_1) | 0;
    result = imul_0(result, 31) + (this.bi_1 == null ? 0 : this.bi_1) | 0;
    return result;
  }
  equals(other) {
    if (this === other)
      return true;
    if (!(other instanceof HabitProgress))
      return false;
    if (!(this.xh_1 === other.xh_1))
      return false;
    if (!(this.yh_1 === other.yh_1))
      return false;
    if (!(this.zh_1 === other.zh_1))
      return false;
    if (!(this.ai_1 == other.ai_1))
      return false;
    if (!(this.bi_1 == other.bi_1))
      return false;
    return true;
  }
}
class OccurrencePlan {
  constructor(day, anchorDay, habit, shift) {
    this.ci_1 = day;
    this.di_1 = anchorDay;
    this.ei_1 = habit;
    this.fi_1 = shift;
  }
  gi(day, recurring, reopen) {
    if (!recurring) {
      reopen(day == null ? null : day + this.fi_1 | 0);
    }
  }
}
class Recurrence {
  constructor(unit, interval, fromCompletion, anchorDay) {
    unit = unit === VOID ? RepeatUnit_Day_getInstance() : unit;
    interval = interval === VOID ? 1 : interval;
    fromCompletion = fromCompletion === VOID ? false : fromCompletion;
    anchorDay = anchorDay === VOID ? null : anchorDay;
    this.md_1 = unit;
    this.nd_1 = interval;
    this.od_1 = fromCompletion;
    this.pd_1 = anchorDay;
    var containsArg = this.nd_1;
    // Inline function 'kotlin.require' call
    // Inline function 'kotlin.require' call
    if (!(1 <= containsArg ? containsArg <= 999 : false)) {
      var message = 'Failed requirement.';
      throw IllegalArgumentException.o(toString_1(message));
    }
    var tmp;
    if (this.pd_1 == null) {
      tmp = true;
    } else {
      var containsArg_0 = this.pd_1;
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
    if (!(!this.md_1.equals(RepeatUnit_Weekday_getInstance()) || this.nd_1 === 1)) {
      var message_1 = 'Failed requirement.';
      throw IllegalArgumentException.o(toString_1(message_1));
    }
  }
  ih() {
    return (this.md_1.equals(RepeatUnit_Weekday_getInstance()) ? 'Every weekday' : 'Every ' + (this.nd_1 === 1 ? '' : '' + this.nd_1 + ' ') + this.md_1.ji_1 + (this.nd_1 === 1 ? '' : 's')) + (this.od_1 ? ' after completion' : '');
  }
  qd(today) {
    var tmp;
    if (this.md_1.equals(RepeatUnit_Weekday_getInstance())) {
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
  ki(scheduled, completed, calendar) {
    var base = this.od_1 ? completed : scheduled;
    var tmp;
    switch (this.md_1.r1_1) {
      case 4:
        // Inline function 'kotlin.comparisons.maxOf' call

        var tmp$ret$0 = Math.max(scheduled, completed);
        tmp = this.qd(tmp$ret$0 + 1 | 0);
        break;
      case 0:
      case 1:
        var step = this.md_1.equals(RepeatUnit_Day_getInstance()) ? this.nd_1 : imul_0(this.nd_1, 7);
        // Inline function 'kotlin.comparisons.maxOf' call

        var b = completed - base | 0;
        var tmp$ret$1 = Math.max(0, b);
        tmp = base + imul_0((tmp$ret$1 / step | 0) + 1 | 0, step) | 0;
        break;
      case 2:
      case 3:
        var step_0 = this.md_1.equals(RepeatUnit_Month_getInstance()) ? this.nd_1 : imul_0(this.nd_1, 12);
        var tmp_0;
        if (this.od_1) {
          tmp_0 = calendar.mi_1(completed);
        } else {
          var tmp1_elvis_lhs = this.pd_1;
          tmp_0 = tmp1_elvis_lhs == null ? calendar.mi_1(base) : tmp1_elvis_lhs;
        }

        var anchor = tmp_0;
        var start = calendar.li_1(base);
        var elapsed = calendar.li_1(completed) - start | 0;
        // Inline function 'kotlin.comparisons.maxOf' call

        var b_0 = elapsed / step_0 | 0;
        var tmp$ret$2 = Math.max(1, b_0);
        var target = start + imul_0(tmp$ret$2, step_0) | 0;
        var candidate = calendar.ni_1(target, anchor);
        tmp = candidate > completed ? candidate : calendar.ni_1(target + step_0 | 0, anchor);
        break;
      default:
        noWhenBranchMatchedException();
        break;
    }
    return tmp;
  }
  oi(scheduled, today, previous, calendar) {
    var anchored = this.pd_1 == null ? this.pi(VOID, VOID, VOID, calendar.mi_1(scheduled)) : this;
    var day = anchored.ki(scheduled, today, calendar);
    var consecutive = today <= scheduled && !(previous.bi_1 == null) && !(previous.ai_1 == null) && anchored.ki(previous.bi_1, previous.ai_1, calendar) === scheduled;
    var streak = consecutive ? incrementCount(previous.yh_1) : 1;
    var tmp = incrementCount(previous.xh_1);
    // Inline function 'kotlin.comparisons.maxOf' call
    var a = previous.zh_1;
    var tmp$ret$0 = Math.max(a, streak);
    var habit = new HabitProgress(tmp, streak, tmp$ret$0, today, scheduled);
    return new OccurrencePlan(day, ensureNotNull(anchored.pd_1), habit, day - scheduled | 0);
  }
  qi(unit, interval, fromCompletion, anchorDay) {
    return new Recurrence(unit, interval, fromCompletion, anchorDay);
  }
  pi(unit, interval, fromCompletion, anchorDay, $super) {
    unit = unit === VOID ? this.md_1 : unit;
    interval = interval === VOID ? this.nd_1 : interval;
    fromCompletion = fromCompletion === VOID ? this.od_1 : fromCompletion;
    anchorDay = anchorDay === VOID ? this.pd_1 : anchorDay;
    return $super === VOID ? this.qi(unit, interval, fromCompletion, anchorDay) : $super.qi.call(this, unit, interval, fromCompletion, anchorDay);
  }
  toString() {
    return 'Recurrence(unit=' + this.md_1.toString() + ', interval=' + this.nd_1 + ', fromCompletion=' + this.od_1 + ', anchorDay=' + this.pd_1 + ')';
  }
  hashCode() {
    var result = this.md_1.hashCode();
    result = imul_0(result, 31) + this.nd_1 | 0;
    result = imul_0(result, 31) + getBooleanHashCode(this.od_1) | 0;
    result = imul_0(result, 31) + (this.pd_1 == null ? 0 : this.pd_1) | 0;
    return result;
  }
  equals(other) {
    if (this === other)
      return true;
    if (!(other instanceof Recurrence))
      return false;
    if (!this.md_1.equals(other.md_1))
      return false;
    if (!(this.nd_1 === other.nd_1))
      return false;
    if (!(this.od_1 === other.od_1))
      return false;
    if (!(this.pd_1 == other.pd_1))
      return false;
    return true;
  }
}
class RecurrenceCalendar {
  constructor(monthIndex, dayOfMonth, inMonth) {
    this.li_1 = monthIndex;
    this.mi_1 = dayOfMonth;
    this.ni_1 = inMonth;
  }
}
class RepeatUnit extends Enum {
  constructor(name, ordinal, label) {
    super(name, ordinal);
    this.ji_1 = label;
  }
}
class ReminderSchedule {
  constructor() {
    ReminderSchedule_instance = this;
    this.ri_1 = Regex.m9('(\\d{1,2}):(\\d{2})\\s*(AM|PM)', RegexOption_IGNORE_CASE_getInstance());
  }
  si(label) {
    // Inline function 'kotlin.text.isEmpty' call
    if (charSequenceLength(label) === 0)
      return null;
    // Inline function 'kotlin.text.trim' call
    var tmp$ret$1 = toString_1(trim(isCharSequence(label) ? label : THROW_CCE()));
    var tmp0_elvis_lhs = this.ri_1.t9(tmp$ret$1);
    var tmp;
    if (tmp0_elvis_lhs == null) {
      return null;
    } else {
      tmp = tmp0_elvis_lhs;
    }
    var match = tmp;
    var minutes = toInt(match.wa().b1(2));
    if (minutes > 59)
      return null;
    var hour = (toInt(match.wa().b1(1)) % 12 | 0) + (equals_0(match.wa().b1(3), 'PM', true) ? 12 : 0) | 0;
    return imul_0(hour, 60) + minutes | 0;
  }
  ti(who) {
    var tmp;
    // Inline function 'kotlin.text.isEmpty' call
    if (charSequenceLength(who) === 0) {
      tmp = true;
    } else {
      tmp = who === 'me';
    }
    return tmp;
  }
  ui(day, time) {
    var tmp;
    if (day == null) {
      tmp = null;
    } else {
      // Inline function 'kotlin.let' call
      var tmp_0 = day * 1440.0;
      var tmp0_elvis_lhs = ReminderSchedule_getInstance().si(time);
      tmp = tmp_0 + (tmp0_elvis_lhs == null ? get_MORNING() : tmp0_elvis_lhs);
    }
    return tmp;
  }
  vi(reminder, moment) {
    var tmp;
    if (reminder instanceof At) {
      tmp = reminder.sd_1;
    } else {
      if (reminder instanceof Before) {
        tmp = moment == null ? null : moment - reminder.rd_1;
      } else {
        noWhenBranchMatchedException();
      }
    }
    return tmp;
  }
  wi(day, time, who, done, reminders, lead) {
    if (done || !this.ti(who))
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
    var moment = this.ui(day, time);
    // Inline function 'kotlin.collections.mutableSetOf' call
    var times = LinkedHashSet.f1();
    var _iterator__ex2g4s = reminders.w();
    while (_iterator__ex2g4s.x()) {
      var r = _iterator__ex2g4s.y();
      var tmp0_safe_receiver = this.vi(r, moment);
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
  xi(day, time, now, afterMinuteStart) {
    if (day == null)
      return false;
    var start = day * 1440.0;
    var tmp0_elvis_lhs = this.si(time);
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
  yi(day, time, now, afterMinuteStart, $super) {
    afterMinuteStart = afterMinuteStart === VOID ? false : afterMinuteStart;
    return $super === VOID ? this.xi(day, time, now, afterMinuteStart) : $super.xi.call(this, day, time, now, afterMinuteStart);
  }
}
class AddReading {
  constructor(text, places, now, morning, afternoon, evening, yearOf, dateOf, dateLabel, weekdayName) {
    this.zi_1 = new TaskParse(text, asList(places), now, new AddCalendar(yearOf, dateOf, dateLabel, weekdayName), new DayParts(morning, afternoon, evening));
    this.title = this.zi_1.ag_1;
    this.dateWord = this.zi_1.ze_1;
    this.dateSet = this.zi_1.ye_1;
    this.dateVal = this.zi_1.cf_1;
    this.day = this.zi_1.bg_1;
    this.time = this.zi_1.af_1;
    var tmp = this;
    var tmp0_safe_receiver = this.zi_1.af_1;
    var tmp_0;
    if (tmp0_safe_receiver == null) {
      tmp_0 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_0 = formatTime(tmp0_safe_receiver);
    }
    var tmp1_elvis_lhs = tmp_0;
    tmp.taskTime = tmp1_elvis_lhs == null ? '' : tmp1_elvis_lhs;
    this.deadlineWord = this.zi_1.mf_1;
    this.deadlineSet = this.zi_1.lf_1;
    this.deadlineAt = this.zi_1.ph();
    this.deadlineVal = this.zi_1.of_1;
    this.deadline = this.zi_1.pf_1;
    var tmp_1 = this;
    var tmp0_safe_receiver_0 = this.zi_1.ph();
    var tmp_2;
    if (tmp0_safe_receiver_0 == null) {
      tmp_2 = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp_2 = formatTime(tmp0_safe_receiver_0);
    }
    var tmp1_elvis_lhs_0 = tmp_2;
    tmp_1.deadlineTime = tmp1_elvis_lhs_0 == null ? '' : tmp1_elvis_lhs_0;
    this.durationMinutes = this.zi_1.yd_1;
    this.prio = this.zi_1.df_1;
    this.prioVal = this.zi_1.ef_1;
    this.projectToken = this.zi_1.ff_1;
    var tmp_3 = this;
    // Inline function 'kotlin.collections.toTypedArray' call
    var this_0 = this.zi_1.gf_1;
    tmp_3.tags = copyToArray(this_0);
    var tmp_4 = this;
    // Inline function 'kotlin.collections.toTypedArray' call
    var this_1 = this.zi_1.hf_1;
    tmp_4.tagsWritten = copyToArray(this_1);
    this.tagVal = this.zi_1.if_1;
    this.who = this.zi_1.jf_1;
    this.whoVal = this.zi_1.kf_1;
    this.assignedTo = this.zi_1.cg_1;
    this.location = this.zi_1.rf_1;
    this.locVal = this.zi_1.sf_1;
    var tmp_5 = this;
    // Inline function 'kotlin.collections.toTypedArray' call
    var this_2 = this.zi_1.tf_1;
    tmp_5.chips = copyToArray(this_2);
    var tmp_6 = this;
    var tmp0_safe_receiver_1 = this.zi_1.ce_1;
    var tmp1_safe_receiver = tmp0_safe_receiver_1 == null ? null : tmp0_safe_receiver_1.md_1;
    tmp_6.unit = tmp1_safe_receiver == null ? null : tmp1_safe_receiver.q1_1;
    var tmp_7 = this;
    var tmp0_safe_receiver_2 = this.zi_1.ce_1;
    var tmp1_elvis_lhs_1 = tmp0_safe_receiver_2 == null ? null : tmp0_safe_receiver_2.nd_1;
    tmp_7.interval = tmp1_elvis_lhs_1 == null ? 1 : tmp1_elvis_lhs_1;
    var tmp_8 = this;
    var tmp0_safe_receiver_3 = this.zi_1.ce_1;
    var tmp1_elvis_lhs_2 = tmp0_safe_receiver_3 == null ? null : tmp0_safe_receiver_3.od_1;
    tmp_8.fromCompletion = tmp1_elvis_lhs_2 == null ? false : tmp1_elvis_lhs_2;
    var tmp_9 = this;
    // Inline function 'kotlin.collections.map' call
    var this_3 = this.zi_1.qf_1;
    // Inline function 'kotlin.collections.mapTo' call
    var destination = ArrayList.a1(collectionSizeOrDefault(this_3, 10));
    var _iterator__ex2g4s = this_3.w();
    while (_iterator__ex2g4s.x()) {
      var item = _iterator__ex2g4s.y();
      var tmp_10;
      if (item instanceof Before) {
        tmp_10 = new Alarm(true, item.rd_1);
      } else {
        if (item instanceof At) {
          tmp_10 = new Alarm(false, item.sd_1);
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
    var this_4 = this.zi_1.hh();
    // Inline function 'kotlin.collections.mapTo' call
    var destination_0 = ArrayList.a1(collectionSizeOrDefault(this_4, 10));
    var _iterator__ex2g4s_0 = this_4.w();
    while (_iterator__ex2g4s_0.x()) {
      var item_0 = _iterator__ex2g4s_0.y();
      var mark = item_0.kb();
      var range = item_0.lb();
      var tmp$ret$13 = new Mark(mark.q1_1, range.lc_1, range.mc_1 + 1 | 0);
      destination_0.v(tmp$ret$13);
    }
    // Inline function 'kotlin.collections.toTypedArray' call
    tmp_11.marks = copyToArray(destination_0);
  }
  aj() {
    return this.title;
  }
  bj() {
    return this.dateWord;
  }
  cj() {
    return this.dateSet;
  }
  dj() {
    return this.dateVal;
  }
  ej() {
    return this.day;
  }
  fj() {
    return this.time;
  }
  gj() {
    return this.taskTime;
  }
  hj() {
    return this.deadlineWord;
  }
  ij() {
    return this.deadlineSet;
  }
  ph() {
    return this.deadlineAt;
  }
  jj() {
    return this.deadlineVal;
  }
  kj() {
    return this.deadline;
  }
  lj() {
    return this.deadlineTime;
  }
  mj() {
    return this.durationMinutes;
  }
  nj() {
    return this.prio;
  }
  oj() {
    return this.prioVal;
  }
  pj() {
    return this.projectToken;
  }
  qj() {
    return this.tags;
  }
  rj() {
    return this.tagsWritten;
  }
  sj() {
    return this.tagVal;
  }
  tj() {
    return this.who;
  }
  uj() {
    return this.whoVal;
  }
  vj() {
    return this.assignedTo;
  }
  wj() {
    return this.location;
  }
  xj() {
    return this.locVal;
  }
  yj() {
    return this.chips;
  }
  zj() {
    return this.unit;
  }
  ak() {
    return this.interval;
  }
  bk() {
    return this.fromCompletion;
  }
  ck() {
    return this.reminders;
  }
  hh() {
    return this.marks;
  }
  withDate(word) {
    return this.zi_1.jh(word);
  }
  withTime(time) {
    return this.zi_1.kh(time);
  }
  withoutDate() {
    return this.zi_1.lh();
  }
  withPrio(priority) {
    return this.zi_1.mh(priority);
  }
  withDuration(minutes) {
    return this.zi_1.nh(minutes);
  }
  withProject(slug) {
    return this.zi_1.oh(slug);
  }
  withDeadline(day, time) {
    return this.zi_1.qh(day, time);
  }
  withReminder(token) {
    return this.zi_1.rh(token);
  }
  withRepeat(phrase) {
    return this.zi_1.sh(phrase);
  }
  withTag(tag) {
    return this.zi_1.th(tag);
  }
  withoutTag(tag) {
    return this.zi_1.uh(tag);
  }
  withPerson(mention) {
    return this.zi_1.vh(mention);
  }
  withPlace(place) {
    return this.zi_1.wh(place);
  }
}
class Alarm {
  constructor(before, minutes) {
    this.before = before;
    this.minutes = minutes;
  }
  dk() {
    return this.before;
  }
  ek() {
    return this.minutes;
  }
}
class CompletedOccurrence {
  constructor(plan) {
    this.fk_1 = plan;
    this.day = this.fk_1.ci_1;
    this.anchorDay = this.fk_1.di_1;
    this.total = this.fk_1.ei_1.xh_1;
    this.streak = this.fk_1.ei_1.yh_1;
    this.best = this.fk_1.ei_1.zh_1;
    this.lastCompleted = ensureNotNull(this.fk_1.ei_1.ai_1);
    this.lastScheduled = ensureNotNull(this.fk_1.ei_1.bi_1);
  }
  ej() {
    return this.day;
  }
  gk() {
    return this.anchorDay;
  }
  hk() {
    return this.total;
  }
  ik() {
    return this.streak;
  }
  jk() {
    return this.best;
  }
  kk() {
    return this.lastCompleted;
  }
  lk() {
    return this.lastScheduled;
  }
  resetChild(day, recurring, reopen) {
    return this.fk_1.gi(day, recurring, reopen);
  }
}
class Mark {
  constructor(mark, start, end) {
    this.mark = mark;
    this.start = start;
    this.end = end;
  }
  mk() {
    return this.mark;
  }
  ba() {
    return this.start;
  }
  nk() {
    return this.end;
  }
}
class RepeatSchedule {
  constructor(monthIndex, dayOfMonth, inMonth) {
    this.ok_1 = new RecurrenceCalendar(monthIndex, dayOfMonth, inMonth);
  }
  next(unit, interval, fromCompletion, anchorDay, scheduled, completed) {
    return (new Recurrence(valueOf(unit), interval, fromCompletion, anchorDay)).ki(scheduled, completed, this.ok_1);
  }
  complete(unit, interval, fromCompletion, anchorDay, scheduled, today, total, streak, best, lastCompleted, lastScheduled) {
    var previous = new HabitProgress(total, streak, best, lastCompleted, lastScheduled);
    var rule = new Recurrence(valueOf(unit), interval, fromCompletion, anchorDay);
    return new CompletedOccurrence(rule.oi(scheduled, today, previous, this.ok_1));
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
    var reminders = this_0.g4();
    // Inline function 'kotlin.collections.toTypedArray' call
    var this_1 = ReminderSchedule_getInstance().wi(day, time, who, done, reminders, lead);
    return copyToArray(this_1);
  }
  deadlinePassed(day, time, now) {
    return ReminderSchedule_getInstance().yi(day, time, now);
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
      return listOf(first(_this__u8e3s4));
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
function first(_this__u8e3s4) {
  if (isInterface(_this__u8e3s4, KtList))
    return first_0(_this__u8e3s4);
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
function toMutableList_0(_this__u8e3s4) {
  return ArrayList.c1(_this__u8e3s4);
}
function first_0(_this__u8e3s4) {
  if (_this__u8e3s4.e1())
    throw NoSuchElementException.k('List is empty.');
  return _this__u8e3s4.b1(0);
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
  return Companion_instance_8.h1(_this__u8e3s4, to, -1);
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
  return _this__u8e3s4.x1_1;
}
function toNumber(_this__u8e3s4) {
  _init_properties_boxedLong_kt__v24qrw();
  return _this__u8e3s4.y1_1 * 4.294967296E9 + getLowBitsUnsigned(_this__u8e3s4);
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
  return _this__u8e3s4.y1_1 === other.y1_1 && _this__u8e3s4.x1_1 === other.x1_1;
}
function hashCode(l) {
  _init_properties_boxedLong_kt__v24qrw();
  return l.x1_1 ^ l.y1_1;
}
function fromInt(value) {
  _init_properties_boxedLong_kt__v24qrw();
  return new Long(value, value < 0 ? -1 : 0);
}
function isNegative(_this__u8e3s4) {
  _init_properties_boxedLong_kt__v24qrw();
  return _this__u8e3s4.y1_1 < 0;
}
function subtract(_this__u8e3s4, other) {
  _init_properties_boxedLong_kt__v24qrw();
  return add(_this__u8e3s4, negate(other));
}
function getLowBitsUnsigned(_this__u8e3s4) {
  _init_properties_boxedLong_kt__v24qrw();
  return _this__u8e3s4.x1_1 >= 0 ? _this__u8e3s4.x1_1 : 4.294967296E9 + _this__u8e3s4.x1_1;
}
function isZero(_this__u8e3s4) {
  _init_properties_boxedLong_kt__v24qrw();
  return _this__u8e3s4.y1_1 === 0 && _this__u8e3s4.x1_1 === 0;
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
  var a48 = _this__u8e3s4.y1_1 >>> 16 | 0;
  var a32 = _this__u8e3s4.y1_1 & 65535;
  var a16 = _this__u8e3s4.x1_1 >>> 16 | 0;
  var a00 = _this__u8e3s4.x1_1 & 65535;
  var b48 = other.y1_1 >>> 16 | 0;
  var b32 = other.y1_1 & 65535;
  var b16 = other.x1_1 >>> 16 | 0;
  var b00 = other.x1_1 & 65535;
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
  var a48 = _this__u8e3s4.y1_1 >>> 16 | 0;
  var a32 = _this__u8e3s4.y1_1 & 65535;
  var a16 = _this__u8e3s4.x1_1 >>> 16 | 0;
  var a00 = _this__u8e3s4.x1_1 & 65535;
  var b48 = other.y1_1 >>> 16 | 0;
  var b32 = other.y1_1 & 65535;
  var b16 = other.x1_1 >>> 16 | 0;
  var b00 = other.x1_1 & 65535;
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
  return (_this__u8e3s4.x1_1 & 1) === 1;
}
function lessThan(_this__u8e3s4, other) {
  _init_properties_boxedLong_kt__v24qrw();
  return compare(_this__u8e3s4, other) < 0;
}
function invert(_this__u8e3s4) {
  _init_properties_boxedLong_kt__v24qrw();
  return new Long(~_this__u8e3s4.x1_1, ~_this__u8e3s4.y1_1);
}
function divide(_this__u8e3s4, other) {
  _init_properties_boxedLong_kt__v24qrw();
  if (isZero(other)) {
    throw Exception.c2('division by zero');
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
      return new Long(_this__u8e3s4.x1_1 >>> numBits_0 | 0 | _this__u8e3s4.y1_1 << (32 - numBits_0 | 0), _this__u8e3s4.y1_1 >> numBits_0);
    } else {
      return new Long(_this__u8e3s4.y1_1 >> (numBits_0 - 32 | 0), _this__u8e3s4.y1_1 >= 0 ? 0 : -1);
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
      return new Long(_this__u8e3s4.x1_1 << numBits_0, _this__u8e3s4.y1_1 << numBits_0 | (_this__u8e3s4.x1_1 >>> (32 - numBits_0 | 0) | 0));
    } else {
      return new Long(0, _this__u8e3s4.x1_1 << (numBits_0 - 32 | 0));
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
  throw IllegalStateException.g2(toString_1(message));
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
  throw NoWhenBranchMatchedException.k2();
}
function THROW_NPE() {
  throw NullPointerException.o2();
}
function THROW_CCE() {
  throw ClassCastException.s2();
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
  return ArrayList.t2(_this__u8e3s4);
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
  var index = binarySearchRange(Digit_getInstance().u2_1, ch);
  var diff = ch - Digit_getInstance().u2_1[index] | 0;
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
  return ArrayList.t2(tmp$ret$0);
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
      list.v2(i, array[i]);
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
  Companion_instance_4.o3(index, $this.z());
  return index;
}
function insertionRangeCheck($this, index) {
  // Inline function 'kotlin.apply' call
  Companion_instance_4.n3(index, $this.z());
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
  _this__u8e3s4.r4_1 = null;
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
  if (!($this.d6_1.b5_1 === $this.f6_1))
    throw ConcurrentModificationException.c6('The backing map has been modified after this entry was obtained.');
}
function _get_capacity__a9k9f3($this) {
  return $this.u4_1.length;
}
function _get_hashSize__tftcho($this) {
  return $this.x4_1.length;
}
function registerModification($this) {
  $this.b5_1 = $this.b5_1 + 1 | 0;
}
function ensureExtraCapacity($this, n) {
  if (shouldCompact($this, n)) {
    compact($this, true);
  } else {
    ensureCapacity($this, $this.z4_1 + n | 0);
  }
}
function shouldCompact($this, extraCapacity) {
  var spareCapacity = _get_capacity__a9k9f3($this) - $this.z4_1 | 0;
  var gaps = $this.z4_1 - $this.z() | 0;
  return spareCapacity < extraCapacity && (gaps + spareCapacity | 0) >= extraCapacity && gaps >= (_get_capacity__a9k9f3($this) / 4 | 0);
}
function ensureCapacity($this, minCapacity) {
  if (minCapacity < 0)
    throw RuntimeException.i6('too many elements');
  if (minCapacity > _get_capacity__a9k9f3($this)) {
    var newSize = Companion_instance_4.j6(_get_capacity__a9k9f3($this), minCapacity);
    $this.u4_1 = copyOfUninitializedElements($this.u4_1, newSize);
    var tmp = $this;
    var tmp0_safe_receiver = $this.v4_1;
    tmp.v4_1 = tmp0_safe_receiver == null ? null : copyOfUninitializedElements(tmp0_safe_receiver, newSize);
    $this.w4_1 = copyOf($this.w4_1, newSize);
    var newHashSize = computeHashSize(Companion_instance_2, newSize);
    if (newHashSize > _get_hashSize__tftcho($this)) {
      rehash($this, newHashSize);
    }
  }
}
function allocateValuesArray($this) {
  var curValuesArray = $this.v4_1;
  if (!(curValuesArray == null))
    return curValuesArray;
  var newValuesArray = arrayOfUninitializedElements(_get_capacity__a9k9f3($this));
  $this.v4_1 = newValuesArray;
  return newValuesArray;
}
function hash($this, key) {
  return key == null ? 0 : imul_0(hashCode_0(key), -1640531527) >>> $this.a5_1 | 0;
}
function compact($this, updateHashArray) {
  var i = 0;
  var j = 0;
  var valuesArray = $this.v4_1;
  while (i < $this.z4_1) {
    var hash = $this.w4_1[i];
    if (hash >= 0) {
      $this.u4_1[j] = $this.u4_1[i];
      if (!(valuesArray == null)) {
        valuesArray[j] = valuesArray[i];
      }
      if (updateHashArray) {
        $this.w4_1[j] = hash;
        $this.x4_1[hash] = j + 1 | 0;
      }
      j = j + 1 | 0;
    }
    i = i + 1 | 0;
  }
  resetRange($this.u4_1, j, $this.z4_1);
  if (valuesArray == null)
    null;
  else {
    resetRange(valuesArray, j, $this.z4_1);
  }
  $this.z4_1 = j;
}
function rehash($this, newHashSize) {
  registerModification($this);
  if ($this.z4_1 > $this.c5_1) {
    compact($this, false);
  }
  $this.x4_1 = new Int32Array(newHashSize);
  $this.a5_1 = computeShift(Companion_instance_2, newHashSize);
  var i = 0;
  while (i < $this.z4_1) {
    var _unary__edvuaz = i;
    i = _unary__edvuaz + 1 | 0;
    if (!putRehash($this, _unary__edvuaz)) {
      throw IllegalStateException.g2('This cannot happen with fixed magic multiplier and grow-only hash array. Have object hashCodes changed?');
    }
  }
}
function putRehash($this, i) {
  var hash_0 = hash($this, $this.u4_1[i]);
  var probesLeft = $this.y4_1;
  while (true) {
    var index = $this.x4_1[hash_0];
    if (index === 0) {
      $this.x4_1[hash_0] = i + 1 | 0;
      $this.w4_1[i] = hash_0;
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
  var probesLeft = $this.y4_1;
  while (true) {
    var index = $this.x4_1[hash_0];
    if (index === 0)
      return -1;
    if (equals($this.u4_1[index - 1 | 0], key))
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
  $this.s5();
  retry: while (true) {
    var hash_0 = hash($this, key);
    var tentativeMaxProbeDistance = coerceAtMost(imul_0($this.y4_1, 2), _get_hashSize__tftcho($this) / 2 | 0);
    var probeDistance = 0;
    while (true) {
      var index = $this.x4_1[hash_0];
      if (index === 0) {
        if ($this.z4_1 >= _get_capacity__a9k9f3($this)) {
          ensureExtraCapacity($this, 1);
          continue retry;
        }
        var _unary__edvuaz = $this.z4_1;
        $this.z4_1 = _unary__edvuaz + 1 | 0;
        var putIndex = _unary__edvuaz;
        $this.u4_1[putIndex] = key;
        $this.w4_1[putIndex] = hash_0;
        $this.x4_1[hash_0] = putIndex + 1 | 0;
        $this.c5_1 = $this.c5_1 + 1 | 0;
        registerModification($this);
        if (probeDistance > $this.y4_1)
          $this.y4_1 = probeDistance;
        return putIndex;
      }
      if (equals($this.u4_1[index - 1 | 0], key)) {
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
  return $this.c5_1 === other.z() && $this.r5(other.p1());
}
var Companion_instance_2;
function Companion_getInstance_2() {
  return Companion_instance_2;
}
function init_kotlin_collections_LinkedHashMap(_this__u8e3s4) {
}
function init_kotlin_collections_LinkedHashSet(_this__u8e3s4) {
}
function init_kotlin_UnsupportedOperationException(_this__u8e3s4) {
  captureStack(_this__u8e3s4, _this__u8e3s4.k4_1);
}
function init_kotlin_IllegalArgumentException(_this__u8e3s4) {
  captureStack(_this__u8e3s4, _this__u8e3s4.n_1);
}
function init_kotlin_RuntimeException(_this__u8e3s4) {
  captureStack(_this__u8e3s4, _this__u8e3s4.h6_1);
}
function init_kotlin_Exception(_this__u8e3s4) {
  captureStack(_this__u8e3s4, _this__u8e3s4.b2_1);
}
function init_kotlin_NoSuchElementException(_this__u8e3s4) {
  captureStack(_this__u8e3s4, _this__u8e3s4.j_1);
}
function init_kotlin_IndexOutOfBoundsException(_this__u8e3s4) {
  captureStack(_this__u8e3s4, _this__u8e3s4.d8_1);
}
function init_kotlin_IllegalStateException(_this__u8e3s4) {
  captureStack(_this__u8e3s4, _this__u8e3s4.f2_1);
}
function init_kotlin_ConcurrentModificationException(_this__u8e3s4) {
  captureStack(_this__u8e3s4, _this__u8e3s4.b6_1);
}
function init_kotlin_ArithmeticException(_this__u8e3s4) {
  captureStack(_this__u8e3s4, _this__u8e3s4.j8_1);
}
function init_kotlin_NumberFormatException(_this__u8e3s4) {
  captureStack(_this__u8e3s4, _this__u8e3s4.p8_1);
}
function init_kotlin_NoWhenBranchMatchedException(_this__u8e3s4) {
  captureStack(_this__u8e3s4, _this__u8e3s4.j2_1);
}
function init_kotlin_NullPointerException(_this__u8e3s4) {
  captureStack(_this__u8e3s4, _this__u8e3s4.n2_1);
}
function init_kotlin_ClassCastException(_this__u8e3s4) {
  captureStack(_this__u8e3s4, _this__u8e3s4.r2_1);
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
  var tmp0_elvis_lhs = $this.e9_1;
  var tmp;
  if (tmp0_elvis_lhs == null) {
    // Inline function 'kotlin.also' call
    var this_0 = new RegExp($this.b9_1, toFlags($this.c9_1, 'yu'));
    $this.e9_1 = this_0;
    tmp = this_0;
  } else {
    tmp = tmp0_elvis_lhs;
  }
  return tmp;
}
function initMatchesEntirePattern($this) {
  var tmp0_elvis_lhs = $this.f9_1;
  var tmp;
  if (tmp0_elvis_lhs == null) {
    // Inline function 'kotlin.run' call
    var tmp_0;
    if (startsWith_0($this.b9_1, _Char___init__impl__6a9atx(94)) && endsWith($this.b9_1, _Char___init__impl__6a9atx(36))) {
      tmp_0 = $this.d9_1;
    } else {
      return new RegExp('^' + trimEnd(trimStart($this.b9_1, charArrayOf([_Char___init__impl__6a9atx(94)])), charArrayOf([_Char___init__impl__6a9atx(36)])) + '$', toFlags($this.c9_1, 'gu'));
    }
    // Inline function 'kotlin.also' call
    var this_0 = tmp_0;
    $this.f9_1 = this_0;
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
  return () => this$0.k9($input, $startIndex);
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
      result.h7(charCodeAt(replacement, _unary__edvuaz_0));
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
        var tmp0_safe_receiver = get(match.ga(), groupName);
        var tmp1_elvis_lhs = tmp0_safe_receiver == null ? null : tmp0_safe_receiver.ha_1;
        result.g7(tmp1_elvis_lhs == null ? '' : tmp1_elvis_lhs);
        index = endIndex + 1 | 0;
      } else {
        var containsArg = charCodeAt(replacement, index);
        if (!(_Char___init__impl__6a9atx(48) <= containsArg ? containsArg <= _Char___init__impl__6a9atx(57) : false))
          throw IllegalArgumentException.o('Invalid capturing group reference');
        var groups = match.ga();
        var endIndex_0 = readGroupIndex(replacement, index, groups.z());
        var groupIndex = toInt(substring(replacement, index, endIndex_0));
        if (groupIndex >= groups.z())
          throw IndexOutOfBoundsException.f8('Group with index ' + groupIndex + ' does not exist');
        var tmp2_safe_receiver = groups.b1(groupIndex);
        var tmp3_elvis_lhs = tmp2_safe_receiver == null ? null : tmp2_safe_receiver.ha_1;
        result.g7(tmp3_elvis_lhs == null ? '' : tmp3_elvis_lhs);
        index = endIndex_0;
      }
    } else {
      result.h7(char);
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
    throw UnsupportedOperationException.w7('Retrieving groups by name is not supported on this platform.');
  } else {
    tmp = tmp0_elvis_lhs;
  }
  var namedGroups = tmp;
  return namedGroups.ia(name);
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
  return it.fa_1;
}
function findNext$o$groups$o$iterator$lambda(this$0) {
  return (it) => this$0.b1(it);
}
function hasOwnPrototypeProperty($this, o, name) {
  // Inline function 'kotlin.js.unsafeCast' call
  return Object.prototype.hasOwnProperty.call(o, name);
}
function advanceToNextCharacter($this, index) {
  if (index < get_lastIndex_0($this.ra_1)) {
    // Inline function 'kotlin.js.asDynamic' call
    // Inline function 'kotlin.js.unsafeCast' call
    var code1 = $this.ra_1.charCodeAt(index);
    if (55296 <= code1 ? code1 <= 56319 : false) {
      // Inline function 'kotlin.js.asDynamic' call
      // Inline function 'kotlin.js.unsafeCast' call
      var code2 = $this.ra_1.charCodeAt(index + 1 | 0);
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
  var tmp2 = new RegExp(Companion_getInstance_3().j9(toString(oldChar)), ignoreCase ? 'gui' : 'gu');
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
function toString_2($this, entry) {
  return toString_3($this, entry.l1()) + '=' + toString_3($this, entry.m1());
}
function toString_3($this, o) {
  return o === $this ? '(this Map)' : toString_0(o);
}
function implFindEntry($this, key) {
  var tmp0 = $this.p1();
  var tmp$ret$0;
  $l$block: {
    // Inline function 'kotlin.collections.firstOrNull' call
    var _iterator__ex2g4s = tmp0.w();
    while (_iterator__ex2g4s.x()) {
      var element = _iterator__ex2g4s.y();
      if (equals(element.l1(), key)) {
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
  return (it) => toString_2(this$0, it);
}
var Companion_instance_6;
function Companion_getInstance_6() {
  return Companion_instance_6;
}
function throwIndexOverflow() {
  throw ArithmeticException.l8('Index overflow has happened.');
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
  throw ArithmeticException.l8('Count overflow has happened.');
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
    return _this__u8e3s4.hb(key);
  var tmp$ret$0;
  $l$block_0: {
    // Inline function 'kotlin.collections.getOrElseIfMissing' call
    var value = _this__u8e3s4.o1(key);
    if (value == null && !_this__u8e3s4.n1(key)) {
      throw NoSuchElementException.k('Key ' + toString_0(key) + ' is missing in the map.');
    } else {
      tmp$ret$0 = value;
      break $l$block_0;
    }
  }
  return tmp$ret$0;
}
function mapOf(pairs) {
  return pairs.length > 0 ? toMap(pairs, LinkedHashMap.t7(mapCapacity(pairs.length))) : emptyMap();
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
    var key = _destruct__k2r9zo.kb();
    var value = _destruct__k2r9zo.lb();
    _this__u8e3s4.a4(key, value);
  }
}
var EmptyMap_instance;
function EmptyMap_getInstance() {
  if (EmptyMap_instance === VOID)
    new EmptyMap();
  return EmptyMap_instance;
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
  while ($this.ub_1.x()) {
    var item = $this.ub_1.y();
    if ($this.xb_1.ac_1(item) === $this.xb_1.zb_1) {
      $this.wb_1 = item;
      $this.vb_1 = 1;
      return Unit_instance;
    }
  }
  $this.vb_1 = 0;
}
function calcNext_0($this) {
  $this.bc_1 = $this.cc_1 === -2 ? $this.dc_1.ec_1() : $this.dc_1.fc_1(ensureNotNull($this.bc_1));
  $this.cc_1 = $this.bc_1 == null ? 0 : 1;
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
  return toCollection(elements, HashSet.x5(mapCapacity(elements.length)));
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
        _this__u8e3s4.h7(element.sc_1);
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
  throw NumberFormatException.r8("Invalid number format: '" + input + "'");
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
  if (startsWith_1(_this__u8e3s4, prefix)) {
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
function startsWith_0(_this__u8e3s4, char, ignoreCase) {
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
function contains_1(_this__u8e3s4, char, ignoreCase) {
  ignoreCase = ignoreCase === VOID ? false : ignoreCase;
  return indexOf_3(_this__u8e3s4, char, VOID, ignoreCase) >= 0;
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
    var inductionVariable = indices.lc_1;
    var last_0 = indices.mc_1;
    var step = indices.nc_1;
    if (step > 0 && inductionVariable <= last_0 || (step < 0 && last_0 <= inductionVariable))
      do {
        var index = inductionVariable;
        inductionVariable = inductionVariable + step | 0;
        if (regionMatches(other, 0, _this__u8e3s4, index, other.length, ignoreCase))
          return index;
      }
       while (!(index === last_0));
  } else {
    var inductionVariable_0 = indices.lc_1;
    var last_1 = indices.mc_1;
    var step_0 = indices.nc_1;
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
  return removeRange_0(_this__u8e3s4, range.ba(), range.ca() + 1 | 0);
}
function padStart_0(_this__u8e3s4, length, padChar) {
  padChar = padChar === VOID ? _Char___init__impl__6a9atx(32) : padChar;
  if (length < 0)
    throw IllegalArgumentException.o('Desired length ' + length + ' is less than zero.');
  if (length <= charSequenceLength(_this__u8e3s4))
    return charSequenceSubSequence(_this__u8e3s4, 0, charSequenceLength(_this__u8e3s4));
  var sb = StringBuilder.k7(length);
  var inductionVariable = 1;
  var last = length - charSequenceLength(_this__u8e3s4) | 0;
  if (inductionVariable <= last)
    do {
      var i = inductionVariable;
      inductionVariable = inductionVariable + 1 | 0;
      sb.h7(padChar);
    }
     while (!(i === last));
  sb.g(_this__u8e3s4);
  return sb;
}
function startsWith_1(_this__u8e3s4, prefix, ignoreCase) {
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
  return replaceRange_0(_this__u8e3s4, range.ba(), range.ca() + 1 | 0, replacement);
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
    throw IndexOutOfBoundsException.f8('End index (' + endIndex + ') is less than start index (' + startIndex + ').');
  if (endIndex === startIndex)
    return charSequenceSubSequence(_this__u8e3s4, 0, charSequenceLength(_this__u8e3s4));
  var sb = StringBuilder.k7(charSequenceLength(_this__u8e3s4) - (endIndex - startIndex | 0) | 0);
  // Inline function 'kotlin.text.appendRange' call
  sb.z8(_this__u8e3s4, 0, startIndex);
  // Inline function 'kotlin.text.appendRange' call
  var endIndex_0 = charSequenceLength(_this__u8e3s4);
  sb.z8(_this__u8e3s4, endIndex, endIndex_0);
  return sb;
}
function replaceRange_0(_this__u8e3s4, startIndex, endIndex, replacement) {
  if (endIndex < startIndex)
    throw IndexOutOfBoundsException.f8('End index (' + endIndex + ') is less than start index (' + startIndex + ').');
  var sb = StringBuilder.f();
  // Inline function 'kotlin.text.appendRange' call
  sb.z8(_this__u8e3s4, 0, startIndex);
  sb.g(replacement);
  // Inline function 'kotlin.text.appendRange' call
  var endIndex_0 = charSequenceLength(_this__u8e3s4);
  sb.z8(_this__u8e3s4, endIndex, endIndex_0);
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
function capTags(tags) {
  // Inline function 'kotlin.collections.distinctBy' call
  var set = HashSet.v5();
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
    dayMonth = Regex.n9('(\\d{1,2})/(\\d{1,2})(?:/(\\d{4}))?');
    spaces = Regex.n9('\\s+');
    nextWord = Regex.n9('^next\\s+|^(?:il\\s+|la\\s+)?prossim[oa]\\s+|\\s+prossim[oa]$');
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
  var _destruct__k2r9zo = m.xa();
  // Inline function 'kotlin.text.Destructured.component1' call
  var hours = _destruct__k2r9zo.tc_1.wa().b1(1);
  // Inline function 'kotlin.text.Destructured.component2' call
  var tight = _destruct__k2r9zo.tc_1.wa().b1(2);
  // Inline function 'kotlin.text.Destructured.component3' call
  var spaced = _destruct__k2r9zo.tc_1.wa().b1(3);
  // Inline function 'kotlin.text.Destructured.component4' call
  var alone = _destruct__k2r9zo.tc_1.wa().b1(4);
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
  var tmp0 = get_durationRe().s9(text);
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
        tmp = to(tmp0_safe_receiver, element.x9());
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
    durationRe = Regex.m9('(?<!\\S)~(?:(\\d{1,2}(?:[.,]\\d)?)\\s?(?:hours|hour|hrs|hr|h|ore|ora)(?:(\\d{1,2})(?:min|m)?|\\s(\\d{1,2})\\s?(?:minutes|minute|minuti|min|m))?|(\\d{1,4})\\s?(?:minutes|minute|minuti|mins|min|m))(?![\\p{L}\\p{N}])', RegexOption_IGNORE_CASE_getInstance());
    bodyRe = Regex.m9('(\\d{1,2}(?:[.,]\\d)?)\\s?(?:hours|hour|hrs|hr|h|ore|ora)(?:(\\d{1,2})(?:min|m)?|\\s(\\d{1,2})\\s?(?:minutes|minute|minuti|min|m))?|(\\d{1,4})\\s?(?:minutes|minute|minuti|mins|min|m)', RegexOption_IGNORE_CASE_getInstance());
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
  var tmp0_elvis_lhs = get_re().q9(text);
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
  var this_0 = m.wa().b1(4).toLowerCase();
  var tmp_0;
  // Inline function 'kotlin.text.isEmpty' call
  if (charSequenceLength(this_0) === 0) {
    // Inline function 'kotlin.text.lowercase' call
    // Inline function 'kotlin.js.asDynamic' call
    tmp_0 = m.m1().toLowerCase();
  } else {
    tmp_0 = this_0;
  }
  var token = tmp_0;
  var tmp1_elvis_lhs = toIntOrNull(m.wa().b1(3));
  var interval = tmp1_elvis_lhs == null ? 1 : tmp1_elvis_lhs;
  var isWeekday = get_weekdayRegex().o9(token);
  var unit = isWeekday || (startsWith(token, 'week') && !(token === 'weekdays') && !(token === 'weekday')) || startsWith(token, 'settiman') ? RepeatUnit_Week_getInstance() : startsWith(token, 'month') || startsWith(token, 'mes') ? RepeatUnit_Month_getInstance() : startsWith(token, 'year') || startsWith(token, 'ann') ? RepeatUnit_Year_getInstance() : setOf_0(['weekday', 'weekdays', 'working day', 'working days']).i1(token) || contains_0(token, 'lavorativ') || contains_0(token, 'ferial') ? RepeatUnit_Weekday_getInstance() : RepeatUnit_Day_getInstance();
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
        var this_1 = m.wa().b1(2);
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
  var this_2 = m.wa().b1(2);
  var tmp$ret$8 = charSequenceLength(this_2) > 0;
  var tmp_4 = new Recurrence(unit, interval, tmp$ret$8);
  var tmp_5 = m.x9();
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
    re = Regex.m9('(?<![\\p{L}\\p{N}])(?:(every|ogni)(!)?\\s+(?:([1-9]\\d{0,2})\\s+)?(weekdays?|working days?|giorn[oi] lavorativ[oi]|giorn[oi] ferial[ei]|days?|weeks?|months?|years?|giorn[oi]|settiman[ae]|mes[ei]|ann[oi]|mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?|luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica)|daily|weekly|monthly|yearly|quotidianamente|tutti i giorni)(?![\\p{L}\\p{N}])', RegexOption_IGNORE_CASE_getInstance());
    weekdayRegex = Regex.m9('mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?|luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica', RegexOption_IGNORE_CASE_getInstance());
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
  var tmp0_safe_receiver = get_AMOUNT_UNIT().t9(e);
  if (tmp0_safe_receiver == null)
    null;
  else {
    // Inline function 'kotlin.let' call
    var unit;
    switch (tmp0_safe_receiver.wa().b1(2)) {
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
    var tmp1_elvis_lhs = toIntOrNull(tmp0_safe_receiver.wa().b1(1));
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
  var tmp1_safe_receiver = get_DATE_START().q9(e);
  var dateWord = tmp1_safe_receiver == null ? null : tmp1_safe_receiver.m1();
  if (!(dateWord == null) && !calendar.bd(dateWord))
    return null;
  // Inline function 'kotlin.text.orEmpty' call
  var tmp$ret$5 = dateWord == null ? '' : dateWord;
  var rest = removePrefix(e, tmp$ret$5);
  var tmp2_safe_receiver = get_PART_WORD().q9(rest);
  var part = tmp2_safe_receiver == null ? null : tmp2_safe_receiver.m1();
  var italian = get_ITALIAN_TIME_WORD().p9(rest);
  // Inline function 'kotlin.text.replace' call
  // Inline function 'kotlin.text.trim' call
  var this_0 = get_PART_OR_AT().v9(rest, '');
  var left = toString_1(trim(isCharSequence(this_0) ? this_0 : THROW_CCE()));
  var tmp_0;
  // Inline function 'kotlin.text.isEmpty' call
  if (charSequenceLength(left) === 0) {
    tmp_0 = null;
  } else {
    var tmp3_elvis_lhs = get_CLOCK_TIME().t9(left);
    var tmp_1;
    if (tmp3_elvis_lhs == null) {
      return null;
    } else {
      tmp_1 = tmp3_elvis_lhs;
    }
    // Inline function 'kotlin.let' call
    var m = tmp_1;
    var h = toInt(m.wa().b1(1));
    // Inline function 'kotlin.text.ifEmpty' call
    var this_1 = m.wa().b1(2);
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
    var this_2 = m.wa().b1(3);
    if (charSequenceLength(this_2) > 0) {
      tmp_3 = !(1 <= h ? h <= 12 : false);
    } else {
      tmp_3 = false;
    }
    if (tmp_3)
      return null;
    if (m.wa().b1(3) === 'pm') {
      if (h < 12)
        h = h + 12 | 0;
    } else {
      if (m.wa().b1(3) === 'am') {
        if (h === 12)
          h = 0;
      } else {
        if (!(part == null) && !setOf_0(['morning', 'mattina']).i1(part) && h < 12)
          h = h + 12 | 0;
        else {
          var tmp_4;
          var tmp_5;
          if (italian && part == null) {
            // Inline function 'kotlin.text.isEmpty' call
            var this_3 = m.wa().b1(2);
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
      tmp_7 = get_DAY_PARTS().o1(part);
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
  var moment = (today + calendar.dd(dateWord, today) | 0) * 1440.0 + at;
  var weekday = setOf_0(['mon', 'tue', 'wed', 'thu', 'fri', 'sat', 'sun', 'lun', 'mar', 'mer', 'gio', 'ven', 'sab', 'dom']).i1(take_0(dateWord, 3));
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
    var date = dayOfMoment(r.sd_1);
    var day;
    switch (date - today | 0) {
      case 0:
        day = 'Today';
        break;
      case 1:
        day = 'Tomorrow';
        break;
      default:
        day = calendar.zc_1(date);
        break;
    }
    tmp = day + ', ' + formatTime(hhmm(numberToInt(r.sd_1 - date * 1440.0)));
  } else {
    if (r instanceof Before) {
      tmp = r.rd_1 === 0 ? 'At its time' : durationLabel(r.rd_1) + ' before';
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
    AMOUNT_UNIT = Regex.n9('(\\d+)\\s?(min|m|h|d)');
    PART_OR_AT = Regex.n9('\\b(morning|afternoon|evening|night|mattina|pomeriggio|sera|notte|at|alle|ore)\\b');
    CLOCK_TIME = Regex.n9('(\\d{1,2})(?:[:.](\\d{2}))?\\s?(am|pm)?');
    DATE_START = Regex.n9('^(?:today|tonight|tomorrow|next week|next\\s+(?:mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?)|(?:il\\s+|la\\s+)?prossim[oa]\\s+(?:luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica)|(?:luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica)\\s+prossim[oa]|mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?|oggi|stasera|stanotte|dopodomani|domani|(?:la\\s+)?prossima\\s+settimana|settimana\\s+prossima|luned[i\xEC]|marted[i\xEC]|mercoled[i\xEC]|gioved[i\xEC]|venerd[i\xEC]|sabato|domenica|(?<![\\p{N}/])\\d{1,2}/\\d{1,2}(?:/\\d{4})?(?![\\p{N}/]))');
    PART_WORD = Regex.n9('\\b(morning|afternoon|evening|night|mattina|pomeriggio|sera|notte)\\b');
    ITALIAN_TIME_WORD = Regex.n9('\\b(alle|ore)\\b');
    MORNING = timeOfDay(9, 0);
    DAY_PARTS = mapOf([to('morning', get_MORNING()), to('afternoon', timeOfDay(15, 0)), to('evening', timeOfDay(19, 0)), to('night', timeOfDay(21, 0)), to('mattina', get_MORNING()), to('pomeriggio', timeOfDay(15, 0)), to('sera', timeOfDay(19, 0)), to('notte', timeOfDay(21, 0))]);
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
  var chars = toCharArray($this.td_1);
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
  var this_0 = Companion_getInstance_9().fh_1.v9(tmp0, ' ');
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
    var tmp0_safe_receiver = parseReminder(m.wa().b1(1), $now, this$0.ud_1);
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
  return tmp.j9(tmp$ret$0);
}
function TaskParse$marks$delegate$lambda(this$0) {
  return () => {
    // Inline function 'kotlin.collections.buildList' call
    // Inline function 'kotlin.collections.buildListInternal' call
    // Inline function 'kotlin.apply' call
    var this_0 = ArrayList.u();
    var tmp0_safe_receiver = this$0.be_1;
    if (tmp0_safe_receiver == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      this_0.v(to(TaskMark_Repeat_getInstance(), tmp0_safe_receiver.jd_1));
    }
    var tmp1_safe_receiver = this$0.uf_1;
    if (tmp1_safe_receiver == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      this_0.v(to(TaskMark_Day_getInstance(), tmp1_safe_receiver));
    }
    var tmp2_safe_receiver = this$0.le_1;
    if (tmp2_safe_receiver == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      this_0.v(to(TaskMark_Time_getInstance(), tmp2_safe_receiver.x9()));
    }
    var tmp3_safe_receiver = this$0.vf_1;
    if (tmp3_safe_receiver == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      this_0.v(to(TaskMark_Time_getInstance(), tmp3_safe_receiver));
    }
    var tmp4_safe_receiver = this$0.he_1;
    if (tmp4_safe_receiver == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      this_0.v(to(TaskMark_Deadline_getInstance(), tmp4_safe_receiver.x9()));
    }
    // Inline function 'kotlin.collections.forEach' call
    var _iterator__ex2g4s = this$0.fe_1.w();
    while (_iterator__ex2g4s.x()) {
      var element = _iterator__ex2g4s.y();
      this_0.v(to(TaskMark_Reminder_getInstance(), element.x9()));
    }
    var tmp5_safe_receiver = this$0.se_1;
    if (tmp5_safe_receiver == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      this_0.v(to(TaskMark_Priority_getInstance(), tmp5_safe_receiver.x9()));
    }
    var tmp6_safe_receiver = this$0.te_1;
    if (tmp6_safe_receiver == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      this_0.v(to(TaskMark_Project_getInstance(), tmp6_safe_receiver.x9()));
    }
    // Inline function 'kotlin.collections.forEach' call
    var _iterator__ex2g4s_0 = this$0.ue_1.w();
    while (_iterator__ex2g4s_0.x()) {
      var element_0 = _iterator__ex2g4s_0.y();
      this_0.v(to(TaskMark_Tag_getInstance(), element_0.x9()));
    }
    var tmp7_safe_receiver = this$0.ve_1;
    if (tmp7_safe_receiver == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      this_0.v(to(TaskMark_Person_getInstance(), tmp7_safe_receiver.x9()));
    }
    var tmp8_safe_receiver = this$0.xe_1;
    if (tmp8_safe_receiver == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      this_0.v(to(TaskMark_Place_getInstance(), tmp8_safe_receiver.x9()));
    }
    var tmp9_safe_receiver = this$0.zd_1;
    if (tmp9_safe_receiver == null)
      null;
    else {
      // Inline function 'kotlin.let' call
      this_0.v(to(TaskMark_Duration_getInstance(), tmp9_safe_receiver));
    }
    // Inline function 'kotlin.collections.map' call
    var this_1 = this_0.g4();
    // Inline function 'kotlin.collections.mapTo' call
    var destination = ArrayList.a1(collectionSizeOrDefault(this_1, 10));
    var _iterator__ex2g4s_1 = this_1.w();
    while (_iterator__ex2g4s_1.x()) {
      var item = _iterator__ex2g4s_1.y();
      var mark = item.kb();
      var range = item.lb();
      var tmp$ret$30 = to(mark, trimmedIn(range, this$0.td_1));
      destination.v(tmp$ret$30);
    }
    // Inline function 'kotlin.collections.filter' call
    // Inline function 'kotlin.collections.filterTo' call
    var destination_0 = ArrayList.u();
    var _iterator__ex2g4s_2 = destination.w();
    while (_iterator__ex2g4s_2.x()) {
      var element_1 = _iterator__ex2g4s_2.y();
      var range_0 = element_1.lb();
      if (!range_0.e1()) {
        destination_0.v(element_1);
      }
    }
    return destination_0;
  };
}
function TaskParse$_get_marks_$ref_t3bun0() {
  return constructCallableReference((p0) => p0.hh(), 1, 0, 0);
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
  switch (part.r1_1) {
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
  var tmp0_elvis_lhs = get_HOUR_MINUTES().t9(raw);
  var tmp;
  if (tmp0_elvis_lhs == null) {
    return raw;
  } else {
    tmp = tmp0_elvis_lhs;
  }
  var m = tmp;
  var h = toInt(m.wa().b1(1));
  return (1 <= h ? h <= 11 : false) ? '' + (h + 12 | 0) + ':' + m.wa().b1(2) : raw;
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
  return (1 <= p ? p <= 3 : false) ? prioMarks(p) + ' ' + Companion_getInstance_9().og_1.o1(p) : 'No priority';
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
  var a = coerceAtLeast(_this__u8e3s4.lc_1, 0);
  var b = coerceAtMost(_this__u8e3s4.mc_1, s.length - 1 | 0);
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
  var tmp0_elvis_lhs = tmp.t9(tmp$ret$1);
  var tmp_0;
  if (tmp0_elvis_lhs == null) {
    return raw;
  } else {
    tmp_0 = tmp0_elvis_lhs;
  }
  var m = tmp_0;
  var h = toInt(m.wa().b1(1));
  // Inline function 'kotlin.text.ifEmpty' call
  var this_0 = m.wa().b1(2);
  var tmp_1;
  // Inline function 'kotlin.text.isEmpty' call
  if (charSequenceLength(this_0) === 0) {
    tmp_1 = '00';
  } else {
    tmp_1 = this_0;
  }
  var min = tmp_1;
  // Inline function 'kotlin.text.ifEmpty' call
  var this_1 = m.wa().b1(3);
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
    HOUR_MINUTES = Regex.n9('(\\d{1,2}):(\\d{2})');
    TIME_WRITTEN = Regex.n9('(\\d{1,2})(?::(\\d{2}))?\\s?(am|pm)?');
  }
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
var static_init_called_2;
function static_init_2() {
  if (static_init_called_2)
    return Unit_instance;
  static_init_called_2 = true;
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
  static_init_2();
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
  static_init_2();
  return RepeatUnit_Day_instance;
}
function RepeatUnit_Week_getInstance() {
  static_init_2();
  return RepeatUnit_Week_instance;
}
function RepeatUnit_Month_getInstance() {
  static_init_2();
  return RepeatUnit_Month_instance;
}
function RepeatUnit_Year_getInstance() {
  static_init_2();
  return RepeatUnit_Year_instance;
}
function RepeatUnit_Weekday_getInstance() {
  static_init_2();
  return RepeatUnit_Weekday_instance;
}
var ReminderSchedule_instance;
function ReminderSchedule_getInstance() {
  if (ReminderSchedule_instance === VOID)
    new ReminderSchedule();
  return ReminderSchedule_instance;
}
var TaskReminders_instance;
function TaskReminders_getInstance() {
  return TaskReminders_instance;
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
initMetadataForClass(HashMap, 'HashMap', HashMap.t4, VOID, [KtMap]);
initMetadataForClass(HashMapEntrySetBase, 'HashMapEntrySetBase', VOID, VOID, [KtSet, Collection]);
initMetadataForClass(HashMapEntrySet, 'HashMapEntrySet');
initMetadataForClass(HashSet, 'HashSet', HashSet.v5, VOID, [KtSet, Collection]);
initMetadataForCompanion(Companion_2);
initMetadataForClass(Itr, 'Itr');
initMetadataForClass(KeysItr, 'KeysItr');
initMetadataForClass(EntriesItr, 'EntriesItr');
initMetadataForClass(EntryRef, 'EntryRef', VOID, VOID, [Entry]);
initMetadataForInterface(InternalMap, 'InternalMap');
protoOf(InternalHashMap).r5 = containsAllEntries;
initMetadataForClass(InternalHashMap, 'InternalHashMap', InternalHashMap.e5, VOID, [InternalMap]);
initMetadataForClass(LinkedHashMap, 'LinkedHashMap', LinkedHashMap.s7, VOID, [KtMap]);
initMetadataForClass(LinkedHashSet, 'LinkedHashSet', LinkedHashSet.f1, VOID, [KtSet, Collection]);
initMetadataForClass(Exception, 'Exception', Exception.a8);
initMetadataForClass(RuntimeException, 'RuntimeException', RuntimeException.v7);
initMetadataForClass(UnsupportedOperationException, 'UnsupportedOperationException', UnsupportedOperationException.l4);
initMetadataForClass(IllegalArgumentException, 'IllegalArgumentException', IllegalArgumentException.z7);
initMetadataForClass(NoSuchElementException, 'NoSuchElementException', NoSuchElementException.c3);
initMetadataForClass(IndexOutOfBoundsException, 'IndexOutOfBoundsException', IndexOutOfBoundsException.e8);
initMetadataForClass(IllegalStateException, 'IllegalStateException', IllegalStateException.g8);
initMetadataForClass(ConcurrentModificationException, 'ConcurrentModificationException', ConcurrentModificationException.u6);
initMetadataForClass(ArithmeticException, 'ArithmeticException', ArithmeticException.k8);
initMetadataForClass(NumberFormatException, 'NumberFormatException', NumberFormatException.q8);
initMetadataForClass(NoWhenBranchMatchedException, 'NoWhenBranchMatchedException', NoWhenBranchMatchedException.k2);
initMetadataForClass(NullPointerException, 'NullPointerException', NullPointerException.o2);
initMetadataForClass(ClassCastException, 'ClassCastException', ClassCastException.s2);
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
protoOf(findNext$1).xa = get_destructured;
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
initMetadataForClass(HabitProgress, 'HabitProgress', HabitProgress);
initMetadataForClass(OccurrencePlan, 'OccurrencePlan');
initMetadataForClass(Recurrence, 'Recurrence', Recurrence);
initMetadataForClass(RecurrenceCalendar, 'RecurrenceCalendar');
initMetadataForClass(RepeatUnit, 'RepeatUnit');
initMetadataForObject(ReminderSchedule, 'ReminderSchedule');
initMetadataForClass(AddReading, 'AddReading');
initMetadataForClass(Alarm, 'Alarm');
initMetadataForClass(CompletedOccurrence, 'CompletedOccurrence');
initMetadataForClass(Mark, 'Mark');
initMetadataForClass(RepeatSchedule, 'RepeatSchedule');
initMetadataForObject(TaskReminders, 'TaskReminders');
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
TaskReminders_instance = new TaskReminders();
//endregion
//region block: exports
TaskReminders.getInstance = TaskReminders_getInstance;
export {
  AddReading as AddReading,
  Alarm as Alarm,
  CompletedOccurrence as CompletedOccurrence,
  Mark as Mark,
  RepeatSchedule as RepeatSchedule,
  TaskReminders as TaskReminders,
};
//endregion
