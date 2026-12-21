# Generics in SysML v2

SysML v2 does not support generics. They are however essential
to model complex and re-usable systems in a type-safe way. This
document aims to document the implementation of generics in SysML 
v2 via model libraries and non-standard implementation of symbol
table construction. While the implementation may be non-standard,
its goal is to remain conservative, i.e., the implementation should
not explicitly recognize models as valid that are not valid in other
standard modeling tools.

## Motivation and Limitations of current KerML/SysML

Lists. How to define them in such a way, that one can define type-safe
functions over lists? Currently, collections are defined in KerML as:

```kerml
abstract datatype Collection {
  feature elements[0..*] nonunique;
}
```

One can define features in SysML typed by them and even specialize the
elements to be Boolean, for example:

```sysmlv2
attribute myCollection : Collections::Collection[1] {
  attribute :>> elements : ScalarValues::Boolean[0..*] nonunique;
}
```

To define a type-safe filter function, one ideally wants to express the
following:

```kerml
function filter<T>(
  collection: T[],
  predicate: (element: T) => boolean
): T[];
```

This is called parametric polymorphism. It lets you write one function or
data type using type variables (commonly called generics or templates) so
it works uniformly across many concrete types without duplicating code.

KerML's best try currently is this:

```kerml
abstract function select {
  in collection: Anything[0..*] ordered nonunique;

  in expr selector[0..*] {
    in argument: Anything[1];
    return : Boolean[1];
  }

  return : Anything[0..*] ordered nonunique;
}
```

The above model of a filter function fails to establish a link between
input type, argument type of the filter function, and output type.

The SysML- and KerML-Team seem to be aware of this shortcoming. The 
`select` function and its syntactic shorthand notation `.?` have an
additional validation rule (they call it a semantic constraint). The 
constraint named `checkSelectExpressionResultSpecialization`, is discussed
in OMG issue KERML-117, and states that the output of the filtering operation
is a specialization of the input:

```ocl
arguments->notEmpty() implies
    result.specializes(arguments->first().result)
```

The validation rule is not part of a KerML model and is instead only 
described in a PDF in OCL-form. OCL is chosen as this expressions effectively
constraints the classes the KerML is built upon, thus the constraint resides 
a meta-level higher than KerML. A modeling tool is respobsible for 
implementing this rule (which is a type constraint) over a library function. 
This is a direct admission of the expressive shortcomings of KerML and thus
by extension SysML v2. KerML is not expressive enough to comprehensively model
a filter function.

## Current Approach to Introduce Generics

### 1. Interpret types with fields of Type `Anything` as generics

Fields with implicit or explicit type `Anything` are used as a marker for generic
types. The following `attribute def` is thus interpreted as generic because the 
field `field` declares no explicit type and thus implicitly is of type `Anything`:

```sysmlv2
attribute def Type { 
  attribute field; 
}
```

In Java-like notation, the `attribute def` is thus understood as:

```java
class Type<E> { }
```

### 2. Interpret fields in generic types to be generic

Fields of declaring types are understood to be of generic type if two conditions 
are met:
1. The declaring type is generic in some type variable `E`
2. The field is of type `Anything`

The above example thus yields the following type in Java:

```java
class Type<E> {
  E field;
}
```

## Potential shortcomings of current approach

The heuristic is a sort of function from standard semantics SysML v2 to extended
semantics "SysML v2.1". The function is not surjective, i.e., there are generic
types (for example in Java), that cannot be reached, particular those that do not
expose a generic field but are generic in some other way, for example in the in- or
ouptut arguments of a method within the type:

```
class Type<E> {
  E myFun();
}
```

Furthermore, the implementation is still ongoing, see #335 for the initial PR.
