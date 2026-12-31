-keep @interface androidx.annotation.ReplaceWith {
  public java.lang.String expression();
  public java.lang.String[] imports();
}
-keep class androidx.core.content.pm.PackageInfoCompat {
  public static long getLongVersionCode(android.content.pm.PackageInfo);
}
-keep class androidx.core.util.Pair {
  public static androidx.core.util.Pair create(java.lang.Object,java.lang.Object);
  java.lang.Object first;
  java.lang.Object second;
}
-keep interface heizige.kk.khatkit.bridge.CardBindable {
  public java.lang.Object bindCard(java.lang.String);
}
-keep interface heizige.kk.khatkit.bridge.impl.MediaDownloadHandler {
  public java.lang.Object download(java.lang.String,java.util.Map,boolean,java.lang.String,java.util.Map,java.io.File,kotlin.jvm.functions.Function2,kotlin.coroutines.Continuation);
}
-keep class heizige.kk.khatkit.dependency.DependencyActivity {
  public android.app.Activity current();
  heizige.kk.khatkit.dependency.DependencyActivity INSTANCE;
}
-keep interface kotlin.Lazy {
  public java.lang.Object getValue();
}
-keep class kotlin.LazyKt {
}
-keep class kotlin.LazyKt__LazyJVMKt {
  public static kotlin.Lazy lazy(kotlin.jvm.functions.Function0);
}
-keep @interface kotlin.Metadata {
  public java.lang.String[] d1();
  public java.lang.String[] d2();
  public int k();
  public int[] mv();
  public int xi();
}
-keep class kotlin.NoWhenBranchMatchedException {
  public <init>();
}
-keep class kotlin.Pair {
  public <init>(java.lang.Object,java.lang.Object);
  public java.lang.Object component1();
  public java.lang.Object component2();
  public java.lang.Object getFirst();
  public java.lang.Object getSecond();
}
-keep class kotlin.Result {
  public static kotlin.Result box-impl(java.lang.Object);
  public static java.lang.Object constructor-impl(java.lang.Object);
  public static java.lang.Throwable exceptionOrNull-impl(java.lang.Object);
  public static boolean isFailure-impl(java.lang.Object);
  public static boolean isSuccess-impl(java.lang.Object);
  public java.lang.Object unbox-impl();
  kotlin.Result$Companion Companion;
}
-keep class kotlin.Result$Companion {
}
-keep class kotlin.ResultKt {
  public static java.lang.Object createFailure(java.lang.Throwable);
  public static void throwOnFailure(java.lang.Object);
}
-keep class kotlin.Triple {
  public <init>(java.lang.Object,java.lang.Object,java.lang.Object);
  public java.lang.Object component1();
  public java.lang.Object component2();
  public java.lang.Object component3();
}
-keep class kotlin.TuplesKt {
  public static kotlin.Pair to(java.lang.Object,java.lang.Object);
}
-keep class kotlin.Unit {
  kotlin.Unit INSTANCE;
}
-keep class kotlin.collections.ArraysKt {
}
-keep class kotlin.collections.ArraysKt___ArraysJvmKt {
  public static byte[] copyOfRange(byte[],int,int);
  public static byte[] plus(byte[],byte[]);
}
-keep class kotlin.collections.ArraysKt___ArraysKt {
  public static java.lang.String joinToString$default(byte[],java.lang.CharSequence,java.lang.CharSequence,java.lang.CharSequence,int,java.lang.CharSequence,kotlin.jvm.functions.Function1,int,java.lang.Object);
  public static java.lang.String joinToString$default(java.lang.Object[],java.lang.CharSequence,java.lang.CharSequence,java.lang.CharSequence,int,java.lang.CharSequence,kotlin.jvm.functions.Function1,int,java.lang.Object);
  public static void reverse(byte[]);
  public static java.util.List sorted(char[]);
}
-keep class kotlin.collections.CollectionsKt {
}
-keep class kotlin.collections.CollectionsKt__CollectionsJVMKt {
  public static java.util.List build(java.util.List);
  public static java.util.List createListBuilder();
  public static java.util.List listOf(java.lang.Object);
}
-keep class kotlin.collections.CollectionsKt__CollectionsKt {
  public static java.util.List emptyList();
  public static java.util.List listOf(java.lang.Object[]);
  public static java.util.List listOfNotNull(java.lang.Object);
  public static java.util.List listOfNotNull(java.lang.Object[]);
  public static void throwCountOverflow();
  public static void throwIndexOverflow();
}
-keep class kotlin.collections.CollectionsKt__IterablesKt {
  public static int collectionSizeOrDefault(java.lang.Iterable,int);
}
-keep class kotlin.collections.CollectionsKt__MutableCollectionsKt {
  public static boolean addAll(java.util.Collection,java.lang.Iterable);
  public static boolean removeAll(java.lang.Iterable,kotlin.jvm.functions.Function1);
}
-keep class kotlin.collections.CollectionsKt___CollectionsKt {
  public static kotlin.sequences.Sequence asSequence(java.lang.Iterable);
  public static java.util.List drop(java.lang.Iterable,int);
  public static java.util.List dropLast(java.util.List,int);
  public static java.lang.Object first(java.lang.Iterable);
  public static java.lang.Object first(java.util.List);
  public static java.lang.Object firstOrNull(java.util.List);
  public static java.lang.Object getOrNull(java.util.List,int);
  public static java.lang.String joinToString$default(java.lang.Iterable,java.lang.CharSequence,java.lang.CharSequence,java.lang.CharSequence,int,java.lang.CharSequence,kotlin.jvm.functions.Function1,int,java.lang.Object);
  public static java.lang.Object lastOrNull(java.util.List);
  public static java.util.List reversed(java.lang.Iterable);
  public static java.util.List sorted(java.lang.Iterable);
  public static java.util.List sortedWith(java.lang.Iterable,java.util.Comparator);
  public static java.util.List take(java.lang.Iterable,int);
  public static java.util.List toList(java.lang.Iterable);
  public static java.util.List toMutableList(java.util.Collection);
}
-keep class kotlin.collections.IntIterator {
  public int nextInt();
}
-keep class kotlin.collections.LongIterator {
  public long nextLong();
}
-keep class kotlin.collections.MapsKt {
}
-keep class kotlin.collections.MapsKt__MapsJVMKt {
  public static java.util.Map build(java.util.Map);
  public static java.util.Map createMapBuilder();
  public static int mapCapacity(int);
  public static java.util.Map mapOf(kotlin.Pair);
  public static java.util.SortedMap sortedMapOf(kotlin.Pair[]);
}
-keep class kotlin.collections.MapsKt__MapsKt {
  public static java.util.Map emptyMap();
  public static java.lang.Object getValue(java.util.Map,java.lang.Object);
  public static java.util.Map mapOf(kotlin.Pair[]);
  public static java.util.Map mutableMapOf(kotlin.Pair[]);
  public static java.util.Map plus(java.util.Map,kotlin.Pair);
}
-keep class kotlin.collections.SetsKt {
}
-keep class kotlin.collections.SetsKt__SetsJVMKt {
  public static java.util.Set setOf(java.lang.Object);
}
-keep class kotlin.collections.SetsKt__SetsKt {
  public static java.util.Set emptySet();
  public static java.util.LinkedHashSet linkedSetOf(java.lang.Object[]);
  public static java.util.Set setOf(java.lang.Object[]);
}
-keep class kotlin.comparisons.ComparisonsKt {
}
-keep class kotlin.comparisons.ComparisonsKt__ComparisonsKt {
  public static int compareValues(java.lang.Comparable,java.lang.Comparable);
}
-keep interface kotlin.coroutines.Continuation {
  public kotlin.coroutines.CoroutineContext getContext();
  public void resumeWith(java.lang.Object);
}
-keep interface kotlin.coroutines.CoroutineContext {
  public kotlin.coroutines.CoroutineContext$Element get(kotlin.coroutines.CoroutineContext$Key);
}
-keep interface kotlin.coroutines.CoroutineContext$Element {
}
-keep interface kotlin.coroutines.CoroutineContext$Key {
}
-keep class kotlin.coroutines.intrinsics.IntrinsicsKt {
}
-keep class kotlin.coroutines.intrinsics.IntrinsicsKt__IntrinsicsJvmKt {
  public static kotlin.coroutines.Continuation intercepted(kotlin.coroutines.Continuation);
}
-keep class kotlin.coroutines.intrinsics.IntrinsicsKt__IntrinsicsKt {
  public static java.lang.Object getCOROUTINE_SUSPENDED();
}
-keep class kotlin.coroutines.jvm.internal.Boxing {
  public static java.lang.Boolean boxBoolean(boolean);
  public static java.lang.Integer boxInt(int);
  public static java.lang.Long boxLong(long);
}
-keep class kotlin.coroutines.jvm.internal.ContinuationImpl {
  public <init>(kotlin.coroutines.Continuation);
}
-keep @interface kotlin.coroutines.jvm.internal.DebugMetadata {
  public java.lang.String c();
  public java.lang.String f();
  public int[] i();
  public int[] l();
  public java.lang.String m();
  public java.lang.String[] n();
  public int[] nl();
  public java.lang.String[] s();
  public int v();
}
-keep class kotlin.coroutines.jvm.internal.DebugProbesKt {
  public static void probeCoroutineSuspended(kotlin.coroutines.Continuation);
}
-keep class kotlin.coroutines.jvm.internal.SpillingKt {
  public static java.lang.Object nullOutSpilledVariable(java.lang.Object);
}
-keep class kotlin.coroutines.jvm.internal.SuspendLambda {
  public <init>(int,kotlin.coroutines.Continuation);
}
-keep interface kotlin.enums.EnumEntries {
}
-keep class kotlin.enums.EnumEntriesKt {
  public static kotlin.enums.EnumEntries enumEntries(java.lang.Enum[]);
}
-keep class kotlin.io.ByteStreamsKt {
  public static byte[] readBytes(java.io.InputStream);
}
-keep class kotlin.io.CloseableKt {
  public static void closeFinally(java.io.Closeable,java.lang.Throwable);
}
-keep interface kotlin.jvm.functions.Function0 {
  public java.lang.Object invoke();
}
-keep interface kotlin.jvm.functions.Function1 {
  public java.lang.Object invoke(java.lang.Object);
}
-keep interface kotlin.jvm.functions.Function2 {
  public java.lang.Object invoke(java.lang.Object,java.lang.Object);
}
-keep interface kotlin.jvm.functions.Function3 {
  public java.lang.Object invoke(java.lang.Object,java.lang.Object,java.lang.Object);
}
-keep class kotlin.jvm.internal.DefaultConstructorMarker {
}
-keep class kotlin.jvm.internal.Intrinsics {
  public static boolean areEqual(java.lang.Object,java.lang.Object);
  public static void checkNotNull(java.lang.Object);
  public static void checkNotNullExpressionValue(java.lang.Object,java.lang.String);
  public static void checkNotNullParameter(java.lang.Object,java.lang.String);
}
-keep class kotlin.jvm.internal.Ref$LongRef {
  public <init>();
  long element;
}
-keep class kotlin.jvm.internal.Ref$ObjectRef {
  public <init>();
  java.lang.Object element;
}
-keep class kotlin.jvm.internal.StringCompanionObject {
  kotlin.jvm.internal.StringCompanionObject INSTANCE;
}
-keep class kotlin.random.Random {
  kotlin.random.Random$Default Default;
}
-keep class kotlin.random.Random$Default {
  public int nextInt(int);
  public long nextLong(long,long);
}
-keep class kotlin.ranges.IntRange {
}
-keep class kotlin.ranges.LongRange {
}
-keep class kotlin.ranges.RangesKt {
}
-keep class kotlin.ranges.RangesKt___RangesKt {
  public static int coerceAtLeast(int,int);
  public static long coerceAtLeast(long,long);
  public static long coerceAtMost(long,long);
  public static int coerceIn(int,int,int);
  public static long coerceIn(long,long,long);
  public static kotlin.ranges.IntRange until(int,int);
  public static kotlin.ranges.LongRange until(int,long);
}
-keep interface kotlin.sequences.Sequence {
  public java.util.Iterator iterator();
}
-keep class kotlin.sequences.SequencesKt {
}
-keep class kotlin.sequences.SequencesKt__SequencesKt {
  public static kotlin.sequences.Sequence asSequence(java.util.Iterator);
}
-keep class kotlin.sequences.SequencesKt___SequencesKt {
  public static java.lang.Object firstOrNull(kotlin.sequences.Sequence);
  public static kotlin.sequences.Sequence map(kotlin.sequences.Sequence,kotlin.jvm.functions.Function1);
  public static kotlin.sequences.Sequence mapNotNull(kotlin.sequences.Sequence,kotlin.jvm.functions.Function1);
  public static java.util.List toList(kotlin.sequences.Sequence);
}
-keep class kotlin.text.CharsKt {
}
-keep class kotlin.text.CharsKt__CharJVMKt {
  public static int checkRadix(int);
}
-keep class kotlin.text.Charsets {
  java.nio.charset.Charset UTF_8;
}
-keep interface kotlin.text.MatchResult {
  public java.util.List getGroupValues();
  public java.lang.String getValue();
}
-keep class kotlin.text.Regex {
  public <init>(java.lang.String);
  public <init>(java.lang.String,kotlin.text.RegexOption);
  public boolean containsMatchIn(java.lang.CharSequence);
  public static kotlin.text.MatchResult find$default(kotlin.text.Regex,java.lang.CharSequence,int,int,java.lang.Object);
  public static kotlin.sequences.Sequence findAll$default(kotlin.text.Regex,java.lang.CharSequence,int,int,java.lang.Object);
  public boolean matches(java.lang.CharSequence);
  public java.lang.String replace(java.lang.CharSequence,java.lang.String);
  public java.lang.String replace(java.lang.CharSequence,kotlin.jvm.functions.Function1);
  public java.lang.String replaceFirst(java.lang.CharSequence,java.lang.String);
  kotlin.text.Regex$Companion Companion;
}
-keep class kotlin.text.Regex$Companion {
  public java.lang.String escape(java.lang.String);
}
-keep enum kotlin.text.RegexOption {
  kotlin.text.RegexOption DOT_MATCHES_ALL;
  kotlin.text.RegexOption IGNORE_CASE;
}
-keep class kotlin.text.StringsKt {
}
-keep class kotlin.text.StringsKt__IndentKt {
  public static java.lang.String trimIndent(java.lang.String);
}
-keep class kotlin.text.StringsKt__StringNumberConversionsJVMKt {
  public static java.lang.Double toDoubleOrNull(java.lang.String);
}
-keep class kotlin.text.StringsKt__StringNumberConversionsKt {
  public static java.lang.Integer toIntOrNull(java.lang.String);
  public static java.lang.Long toLongOrNull(java.lang.String);
}
-keep class kotlin.text.StringsKt__StringsJVMKt {
  public static boolean endsWith$default(java.lang.String,java.lang.String,boolean,int,java.lang.Object);
  public static boolean equals(java.lang.String,java.lang.String,boolean);
  public static java.lang.String repeat(java.lang.CharSequence,int);
  public static java.lang.String replace$default(java.lang.String,char,char,boolean,int,java.lang.Object);
  public static java.lang.String replace$default(java.lang.String,java.lang.String,java.lang.String,boolean,int,java.lang.Object);
  public static boolean startsWith$default(java.lang.String,java.lang.String,boolean,int,java.lang.Object);
  public static boolean startsWith(java.lang.String,java.lang.String,boolean);
}
-keep class kotlin.text.StringsKt__StringsKt {
  public static boolean contains$default(java.lang.CharSequence,char,boolean,int,java.lang.Object);
  public static boolean contains$default(java.lang.CharSequence,java.lang.CharSequence,boolean,int,java.lang.Object);
  public static boolean contains(java.lang.CharSequence,java.lang.CharSequence,boolean);
  public static boolean endsWith$default(java.lang.CharSequence,char,boolean,int,java.lang.Object);
  public static int indexOf$default(java.lang.CharSequence,char,int,boolean,int,java.lang.Object);
  public static int indexOf$default(java.lang.CharSequence,java.lang.String,int,boolean,int,java.lang.Object);
  public static boolean isBlank(java.lang.CharSequence);
  public static kotlin.sequences.Sequence lineSequence(java.lang.CharSequence);
  public static java.lang.String removePrefix(java.lang.String,java.lang.CharSequence);
  public static java.util.List split$default(java.lang.CharSequence,char[],boolean,int,int,java.lang.Object);
  public static java.util.List split$default(java.lang.CharSequence,java.lang.String[],boolean,int,int,java.lang.Object);
  public static boolean startsWith$default(java.lang.CharSequence,char,boolean,int,java.lang.Object);
  public static java.lang.String substringAfter$default(java.lang.String,char,java.lang.String,int,java.lang.Object);
  public static java.lang.String substringAfter(java.lang.String,char,java.lang.String);
  public static java.lang.String substringAfter(java.lang.String,java.lang.String,java.lang.String);
  public static java.lang.String substringAfterLast$default(java.lang.String,char,java.lang.String,int,java.lang.Object);
  public static java.lang.String substringAfterLast(java.lang.String,char,java.lang.String);
  public static java.lang.String substringBefore$default(java.lang.String,char,java.lang.String,int,java.lang.Object);
  public static java.lang.String substringBefore$default(java.lang.String,java.lang.String,java.lang.String,int,java.lang.Object);
  public static java.lang.String substringBefore(java.lang.String,char,java.lang.String);
  public static java.lang.String substringBeforeLast$default(java.lang.String,char,java.lang.String,int,java.lang.Object);
  public static java.lang.String substringBeforeLast(java.lang.String,char,java.lang.String);
  public static java.lang.CharSequence trim(java.lang.CharSequence);
  public static java.lang.String trim(java.lang.String,char[]);
  public static java.lang.String trimEnd(java.lang.String,char[]);
  public static java.lang.CharSequence trimStart(java.lang.CharSequence);
  public static java.lang.String trimStart(java.lang.String,char[]);
}
-keep class kotlin.text.StringsKt___StringsKt {
  public static char first(java.lang.CharSequence);
  public static char random(java.lang.CharSequence,kotlin.random.Random);
  public static java.lang.CharSequence reversed(java.lang.CharSequence);
  public static java.lang.String take(java.lang.String,int);
}
-keep class kotlinx.coroutines.AwaitKt {
  public static java.lang.Object awaitAll(java.util.Collection,kotlin.coroutines.Continuation);
}
-keep class kotlinx.coroutines.BuildersKt {
  public static kotlinx.coroutines.Deferred async$default(kotlinx.coroutines.CoroutineScope,kotlin.coroutines.CoroutineContext,kotlinx.coroutines.CoroutineStart,kotlin.jvm.functions.Function2,int,java.lang.Object);
  public static java.lang.Object runBlockingK(kotlin.coroutines.CoroutineContext,kotlin.jvm.functions.Function2);
  public static java.lang.Object withContext(kotlin.coroutines.CoroutineContext,kotlin.jvm.functions.Function2,kotlin.coroutines.Continuation);
}
-keep interface kotlinx.coroutines.CancellableContinuation {
  public boolean isActive();
}
-keep class kotlinx.coroutines.CancellableContinuationImpl {
  public <init>(kotlin.coroutines.Continuation,int);
  public java.lang.Object getResult();
  public void initCancellability();
}
-keep interface kotlinx.coroutines.CompletableDeferred {
  public boolean complete(java.lang.Object);
}
-keep class kotlinx.coroutines.CompletableDeferredKt {
  public static kotlinx.coroutines.CompletableDeferred CompletableDeferred$default(kotlinx.coroutines.Job,int,java.lang.Object);
}
-keep class kotlinx.coroutines.CoroutineDispatcher {
}
-keep interface kotlinx.coroutines.CoroutineScope {
}
-keep class kotlinx.coroutines.CoroutineScopeKt {
  public static java.lang.Object coroutineScope(kotlin.jvm.functions.Function2,kotlin.coroutines.Continuation);
}
-keep enum kotlinx.coroutines.CoroutineStart {
}
-keep interface kotlinx.coroutines.Deferred {
  public java.lang.Object await(kotlin.coroutines.Continuation);
}
-keep class kotlinx.coroutines.DelayKt {
  public static java.lang.Object delay(long,kotlin.coroutines.Continuation);
}
-keep class kotlinx.coroutines.Dispatchers {
  public static kotlinx.coroutines.CoroutineDispatcher getIO();
  public static kotlinx.coroutines.MainCoroutineDispatcher getMain();
}
-keep interface kotlinx.coroutines.DisposableHandle {
  public void dispose();
}
-keep interface kotlinx.coroutines.Job {
  public static void cancel$default(kotlinx.coroutines.Job,java.util.concurrent.CancellationException,int,java.lang.Object);
  public kotlinx.coroutines.DisposableHandle invokeOnCompletion(kotlin.jvm.functions.Function1);
  kotlinx.coroutines.Job$Key Key;
}
-keep class kotlinx.coroutines.Job$Key {
}
-keep class kotlinx.coroutines.JobKt {
  public static void ensureActive(kotlin.coroutines.CoroutineContext);
}
-keep class kotlinx.coroutines.MainCoroutineDispatcher {
  public kotlinx.coroutines.MainCoroutineDispatcher getImmediate();
}
-keep class kotlinx.coroutines.TimeoutKt {
  public static java.lang.Object withTimeout(long,kotlin.jvm.functions.Function2,kotlin.coroutines.Continuation);
  public static java.lang.Object withTimeoutOrNull(long,kotlin.jvm.functions.Function2,kotlin.coroutines.Continuation);
}
-keep interface kotlinx.coroutines.sync.Mutex {
  public java.lang.Object lock(java.lang.Object,kotlin.coroutines.Continuation);
  public void unlock(java.lang.Object);
}
-keep class kotlinx.coroutines.sync.MutexKt {
  public static kotlinx.coroutines.sync.Mutex Mutex$default(boolean,int,java.lang.Object);
}
-keep interface okhttp3.Call {
  public void cancel();
  public okhttp3.Response execute();
}
-keep class okhttp3.Cookie {
  public java.lang.String name();
  public java.lang.String value();
}
-keep class okhttp3.Cookie$Builder {
  public <init>();
  public okhttp3.Cookie build();
  public okhttp3.Cookie$Builder domain(java.lang.String);
  public okhttp3.Cookie$Builder name(java.lang.String);
  public okhttp3.Cookie$Builder path(java.lang.String);
  public okhttp3.Cookie$Builder value(java.lang.String);
}
-keep interface okhttp3.CookieJar {
  public java.util.List loadForRequest(okhttp3.HttpUrl);
  public void saveFromResponse(okhttp3.HttpUrl,java.util.List);
}
-keep class okhttp3.FormBody {
}
-keep class okhttp3.FormBody$Builder {
  public <init>(java.nio.charset.Charset,int,kotlin.jvm.internal.DefaultConstructorMarker);
  public okhttp3.FormBody$Builder add(java.lang.String,java.lang.String);
  public okhttp3.FormBody build();
}
-keep class okhttp3.Headers {
  public java.lang.String get(java.lang.String);
  public int hashCode();
  public java.util.Set names();
  public java.util.List values(java.lang.String);
}
-keep class okhttp3.Headers$Builder {
  public <init>();
  public okhttp3.Headers$Builder add(java.lang.String,java.lang.String);
  public okhttp3.Headers build();
}
-keep class okhttp3.HttpUrl {
  public int hashCode();
  public java.lang.String host();
  public boolean isHttps();
  public int port();
  public okhttp3.HttpUrl resolve(java.lang.String);
  public java.lang.String scheme();
  public java.lang.String toString();
  okhttp3.HttpUrl$Companion Companion;
}
-keep class okhttp3.HttpUrl$Companion {
  public okhttp3.HttpUrl get(java.lang.String);
  public okhttp3.HttpUrl parse(java.lang.String);
}
-keep class okhttp3.MediaType {
  okhttp3.MediaType$Companion Companion;
}
-keep class okhttp3.MediaType$Companion {
  public okhttp3.MediaType get(java.lang.String);
}
-keep class okhttp3.OkHttpClient {
  public okhttp3.OkHttpClient$Builder newBuilder();
  public okhttp3.Call newCall(okhttp3.Request);
}
-keep class okhttp3.OkHttpClient$Builder {
  public <init>();
  public okhttp3.OkHttpClient build();
  public okhttp3.OkHttpClient$Builder callTimeout(long,java.util.concurrent.TimeUnit);
  public okhttp3.OkHttpClient$Builder connectTimeout(long,java.util.concurrent.TimeUnit);
  public okhttp3.OkHttpClient$Builder cookieJar(okhttp3.CookieJar);
  public okhttp3.OkHttpClient$Builder followRedirects(boolean);
  public okhttp3.OkHttpClient$Builder followSslRedirects(boolean);
  public okhttp3.OkHttpClient$Builder readTimeout(long,java.util.concurrent.TimeUnit);
}
-keep class okhttp3.Request {
  public java.lang.String header(java.lang.String);
  public okhttp3.HttpUrl url();
}
-keep class okhttp3.Request$Builder {
  public <init>();
  public okhttp3.Request build();
  public okhttp3.Request$Builder get();
  public okhttp3.Request$Builder head();
  public okhttp3.Request$Builder header(java.lang.String,java.lang.String);
  public okhttp3.Request$Builder headers(okhttp3.Headers);
  public okhttp3.Request$Builder method(java.lang.String,okhttp3.RequestBody);
  public okhttp3.Request$Builder patch(okhttp3.RequestBody);
  public okhttp3.Request$Builder post(okhttp3.RequestBody);
  public okhttp3.Request$Builder url(java.lang.String);
  public okhttp3.Request$Builder url(okhttp3.HttpUrl);
}
-keep class okhttp3.RequestBody {
  public <init>();
  public long contentLength();
  public okhttp3.MediaType contentType();
  public void writeTo(okio.BufferedSink);
  okhttp3.RequestBody$Companion Companion;
}
-keep class okhttp3.RequestBody$Companion {
  public static okhttp3.RequestBody create$default(okhttp3.RequestBody$Companion,java.lang.String,okhttp3.MediaType,int,java.lang.Object);
  public okhttp3.RequestBody create(java.lang.String,okhttp3.MediaType);
}
-keep class okhttp3.Response {
  public okhttp3.ResponseBody body();
  public void close();
  public int code();
  public static java.lang.String header$default(okhttp3.Response,java.lang.String,java.lang.String,int,java.lang.Object);
  public okhttp3.Headers headers();
  public java.util.List headers(java.lang.String);
  public boolean isSuccessful();
  public okhttp3.Request request();
}
-keep class okhttp3.ResponseBody {
  public java.io.InputStream byteStream();
  public void close();
  public long contentLength();
  public java.lang.String string();
}
-keep interface okio.BufferedSink {
  public okio.BufferedSink write(byte[]);
  public okio.BufferedSink write(byte[],int,int);
}
-keep @interface org.jspecify.annotations.NullMarked {
}
