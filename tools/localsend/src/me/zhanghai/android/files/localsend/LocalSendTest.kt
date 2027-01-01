/*
 * Copyright (c) 2027 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.localsend

import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.InputStream
import java.net.InetAddress
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random

/** The two sides of the plugin against each other, through this computer's own network. */
class LocalSendTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val home: InetAddress = InetAddress.getByName("127.0.0.1")
    private lateinit var folder: File
    private lateinit var receiver: Receiver
    private lateinit var sender: Sender
    private var pin: String? = null
    private var isOn = true
    private var answer: (Receiver.Offer) -> Receiver.Answer = { Receiver.Answer.ACCEPT }
    private val busy = AtomicInteger()
    private val offers = ArrayList<Receiver.Offer>()
    @Volatile
    private var incoming: Transfer? = null
    private val received = ArrayList<File>()

    private fun device(identity: Identity, port: Int, name: String) = Device(name, "Test", "mobile", identity.fingerprint, port, true, home)

    private val target get() = device(theirs, receiver.port, "Receiver")

    @Before
    fun setUp() {
        folder = temporary.newFolder("received")
        receiver = Receiver(theirs, 0, object : Receiver.Host {
            override fun device() = target
            override fun folder() = folder.takeIf { isOn }
            override fun pin() = pin
            override fun ask(offer: Receiver.Offer): Receiver.Answer {
                offers += offer
                return answer(offer)
            }
            override fun onDevice(device: Device) = Unit
            override fun onBusy(isBusy: Boolean) { busy.addAndGet(if (isBusy) 1 else -1) }
            override fun onTransfer(transfer: Transfer) { incoming = transfer }
            override fun onReceived(transfer: Transfer, files: List<File>) { received += files }
        })
        receiver.start()
        sender = Sender(ours) { device(ours, 1, "Sender") }
    }

    @After
    fun tearDown() {
        receiver.close()
    }

    private fun item(name: String, bytes: ByteArray, modified: Long = 0) =
        Sender.Item(name, bytes.size.toLong(), "application/octet-stream", modified) { bytes.inputStream() }

    private fun send(vararg items: Sender.Item, pin: String? = null, to: Device = target): Transfer =
        sender.Delivery(to, items.toList()).apply { run(pin) }.transfer

    /** Nothing is left open or half written, and another delivery can come. */
    private fun assertRested() {
        val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        // The upload that was cut deletes its part on its own thread, right after the session ends.
        while ((busy.get() != 0 || Receiver.partsFolder(folder).exists()) && System.nanoTime() < end) Thread.sleep(20)
        assertEquals(0, busy.get())
        assertFalse(Receiver.partsFolder(folder).exists())
    }

    @Test
    fun `files and folders arrive whole, with their dates`() {
        val big = Random(1).nextBytes(7_000_001)
        val time = 1_700_000_000_000
        val files = listOf(item("big.bin", big, time), item("fotos/año/龙.txt", "hola".toByteArray()), item("empty", ByteArray(0))) +
            (1..40).map { item("many/$it.txt", "$it".toByteArray()) }
        val transfer = send(*files.toTypedArray())
        assertEquals(transfer.error, Transfer.State.DONE, transfer.state)
        assertEquals(43, transfer.filesDone)
        assertEquals(transfer.totalSize, transfer.moved.get())
        assertArrayEquals(big, File(folder, "big.bin").readBytes())
        assertEquals(time, File(folder, "big.bin").lastModified())
        assertEquals("hola", File(folder, "fotos/año/龙.txt").readText())
        assertEquals(0, File(folder, "empty").length())
        assertEquals(40, File(folder, "many").list()!!.size)
        assertRested()
        assertEquals(43, received.size)
        assertEquals("Sender", offers.single().device.alias)
        assertEquals(Transfer.State.DONE, incoming!!.state)
    }

    @Test
    fun `nothing that was there is replaced`() {
        File(folder, "a.txt").writeText("mine")
        send(item("a.txt", "new".toByteArray()))
        assertEquals("mine", File(folder, "a.txt").readText())
        assertEquals("new", File(folder, "a (2).txt").readText())
    }

    @Test
    fun `a text is a message`() {
        answer = { if (it.message == "hola 龙") Receiver.Answer.DONE else Receiver.Answer.REFUSE }
        assertEquals(Transfer.State.DONE, send(Sender.message("hola 龙")).state)
        assertEquals(0, folder.list()!!.size)
        assertRested()
    }

    @Test
    fun `who says no gets nothing, and is not asked for ever`() {
        answer = { Receiver.Answer.REFUSE }
        repeat(3) { assertEquals(Transfer.State.REFUSED, send(item("a", ByteArray(3))).state) }
        val transfer = send(item("a", ByteArray(3)))
        assertEquals(Transfer.State.FAILED, transfer.state)
        assertEquals("Too many requests", transfer.error)
        assertEquals(3, offers.size)
        assertRested()
        isOn = false
        assertEquals(Transfer.State.REFUSED, send(item("a", ByteArray(3))).state)
    }

    @Test
    fun `the PIN is needed, and cannot be guessed`() {
        pin = "1234"
        fun wrong(given: String?) = try {
            send(item("a", ByteArray(3)), pin = given)
            fail()
            null
        } catch (e: Sender.PinException) {
            e.isWrong
        }
        assertEquals(false, wrong(null))
        assertEquals(Transfer.State.DONE, send(item("a", ByteArray(3)), pin = "1234").state)
        repeat(3) { assertEquals(true, wrong("000$it")) }
        assertEquals("Too many requests", send(item("a", ByteArray(3)), pin = "1234").error)
        assertEquals(1, offers.size)
    }

    @Test
    fun `another device in the same address gets nothing`() {
        val transfer = send(item("a", ByteArray(3)), to = device(ours, receiver.port, "Receiver"))
        assertEquals(Transfer.State.FAILED, transfer.state)
        assertEquals(0, offers.size)
        assertRested()
    }

    @Test
    fun `a device that is asked says who it is by its certificate`() {
        val found = sender.register(home, receiver.port, true, 3000)!!
        assertEquals(theirs.fingerprint, found.fingerprint)
        assertEquals("Receiver", found.alias)
        assertNull(sender.register(home, receiver.port, false, 1000))
    }

    /** Gives a little at a time, and never ends by itself. */
    private class Slow(private val started: CountDownLatch) : InputStream() {
        override fun read(): Int = 0
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            started.countDown()
            Thread.sleep(5)
            return minOf(len, 10_000)
        }
    }

    private fun startSlow(): Pair<Sender.Delivery, Thread> {
        val started = CountDownLatch(1)
        val delivery = sender.Delivery(target, listOf(item("done.txt", "x".toByteArray()), Sender.Item("slow", 1L shl 30, "x/y", 0) { Slow(started) }))
        val thread = Thread { delivery.run(null) }.apply { start() }
        assertTrue(started.await(10, TimeUnit.SECONDS))
        val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (((incoming?.moved?.get() ?: 0) < 50_000 || incoming?.filesDone != 1 || delivery.transfer.filesDone != 1) && System.nanoTime() < end) Thread.sleep(10)
        return delivery to thread
    }

    @Test
    fun `the one that sends can stop it`() {
        val (delivery, thread) = startSlow()
        delivery.cancel()
        thread.join(5000)
        assertFalse(thread.isAlive)
        assertEquals(Transfer.State.CANCELLED, delivery.transfer.state)
        assertRested()
        assertEquals(Transfer.State.CANCELLED, incoming!!.state)
        assertEquals(listOf("done.txt"), folder.list()!!.toList())
        assertEquals(Transfer.State.DONE, send(item("after", ByteArray(5))).state)
    }

    @Test
    fun `the one that receives can stop it`() {
        val (delivery, thread) = startSlow()
        receiver.cancel(incoming!!)
        thread.join(5000)
        assertFalse(thread.isAlive)
        assertEquals(Transfer.State.FAILED, delivery.transfer.state)
        assertEquals(1, delivery.transfer.filesFailed)
        assertRested()
        assertEquals(listOf("done.txt"), folder.list()!!.toList())
    }

    @Test
    fun `turning it off in the middle leaves nothing behind`() {
        val (_, thread) = startSlow()
        receiver.close()
        thread.join(5000)
        assertFalse(thread.isAlive)
        assertRested()
        assertEquals(listOf("done.txt"), folder.list()!!.toList())
    }

    @Test
    fun `who gives up while the person is asked frees the place`() {
        val asked = CountDownLatch(1)
        answer = {
            asked.countDown()
            Thread.sleep(60_000)
            Receiver.Answer.ACCEPT
        }
        val delivery = sender.Delivery(target, listOf(item("a", ByteArray(3))))
        val thread = Thread { delivery.run(null) }.apply { start() }
        assertTrue(asked.await(5, TimeUnit.SECONDS))
        assertEquals("Blocked by another session", send(item("b", ByteArray(3))).error)
        delivery.cancel()
        thread.join(5000)
        assertFalse(thread.isAlive)
        assertEquals(Transfer.State.CANCELLED, delivery.transfer.state)
        assertRested()
        answer = { Receiver.Answer.ACCEPT }
        assertEquals(Transfer.State.DONE, send(item("c", ByteArray(3))).state)
    }

    /** As another program would do it, over its own connection. */
    private fun raw(path: String, body: String, headers: String = "Content-Length: ${body.toByteArray().size}\r\n"): Pair<Int, String> {
        val socket = ours.context().socketFactory.createSocket(Socket(home, receiver.port), null, receiver.port, true)
        return socket.use {
            it.soTimeout = 5000
            it.getOutputStream().write("POST /api/localsend/v2/$path HTTP/1.1\r\nHost: x\r\nConnection: close\r\n$headers\r\n$body".toByteArray())
            val answer = it.getInputStream().readBytes().toString(Charsets.UTF_8)
            answer.split(' ')[1].toInt() to answer.substringAfter("\r\n\r\n")
        }
    }

    private fun offer(name: String, size: Int = 3, extra: String = "", fingerprint: String = ours.fingerprint) = raw(
        "prepare-upload", """{"info":{"alias":"x","fingerprint":"$fingerprint"},"files":{"f":{"id":"f","fileName":${JSONObject.quote(name)},"size":$size,"fileType":"a/b"$extra}}}"""
    )

    private fun upload(offer: Pair<Int, String>, body: String, headers: String? = null): Int {
        val json = JSONObject(offer.second)
        val path = "upload?sessionId=${json.getString("sessionId")}&fileId=f&token=${json.getJSONObject("files").getString("f")}"
        return (if (headers == null) raw(path, body) else raw(path, body, headers)).first
    }

    @Test
    fun `a name that leaves the folder is not taken`() {
        for (name in listOf("../a", "/etc/a", "a/../../b", "..", "\\a", "a\\..\\b", "", "/", ".. /a")) assertEquals(name, 400, offer(name).first)
        assertEquals(0, offers.size)
        assertRested()
        assertEquals(listOf("a_b", "c_d.txt"), Names.split("./a:b//c\u0007d.txt. "))
        assertEquals("untitled", Names.clean("..."))
        val long = Names.clean("龙".repeat(300) + ".jpeg")
        assertTrue(long.toByteArray().size <= 240 && long.endsWith("龙.jpeg"))
    }

    @Test
    fun `a link of the folder is not followed out of it`() {
        val outside = temporary.newFolder("outside")
        java.nio.file.Files.createSymbolicLink(File(folder, "link").toPath(), outside.toPath())
        assertEquals(500, upload(offer("link/a"), "abc"))
        assertEquals(0, outside.list()!!.size)
    }

    @Test
    fun `what is not as announced is not kept`() {
        val longer = offer("a")
        assertEquals(400, upload(longer, "abcd"))
        assertEquals(200, upload(longer, "abc"))
        assertRested()
        val changed = offer("b", extra = ""","sha256":"ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"""")
        assertEquals(422, upload(changed, "abd"))
        assertEquals(200, upload(changed, "3\r\n".let { "1\r\na\r\n2;x=y\r\nbc\r\n0\r\n\r\n" }, "Transfer-Encoding: chunked\r\n"))
        assertRested()
        assertEquals(setOf("a", "b"), folder.list()!!.toSet())
        assertEquals("abc", File(folder, "b").readText())
    }

    @Test
    fun `who lies or makes no sense gets an error`() {
        assertEquals(403, offer("a", fingerprint = theirs.fingerprint).first)
        assertEquals(400, raw("prepare-upload", "{").first)
        assertEquals(413, raw("register", "", "Content-Length: 99999999\r\n").first)
        assertEquals(400, raw("register", "", "Content-Length: -5\r\n").first)
        assertEquals(431, raw("register", "", "X: ${"y".repeat(20_000)}\r\n").first)
        assertEquals(403, raw("upload?sessionId=a&fileId=f&token=b", "abc").first)
        assertEquals(404, raw("other", "").first)
        assertEquals(200, raw("cancel?sessionId=a", "").first)
        assertEquals(0, offers.size)
        assertRested()
    }

    @Test
    fun `the key is kept`() {
        val file = File(temporary.root, "key")
        val first = Identity.get(file)
        assertEquals(first.fingerprint, Identity.get(file).fingerprint)
        assertEquals(64, first.fingerprint.length)
        file.writeText("broken")
        assertNotNull(Identity.get(file))
    }

    @Test
    fun `dates of other devices are understood`() {
        assertEquals(1_798_797_600_123, Dates.parse("2027-01-01T10:00:00.123456Z"))
        assertEquals(1_798_797_600_000, Dates.parse("2027-01-01T12:00:00+02:00"))
        assertEquals(0, Dates.parse("yesterday"))
        assertEquals("2027-01-01T10:00:00Z", Dates.format(1_798_797_600_123))
    }

    @Test
    fun `names of devices are only a name`() {
        assertEquals("abc", Device.clean("a\u202Eb\nc\u0000", 60))
        assertEquals("aaa…", Device.clean("a".repeat(900), 3))
    }

    @Test
    fun `the texts are in all the languages`() {
        assertTrue(Texts.isComplete())
        assertEquals("100%s", Texts.TO.get("100%s").substringAfter(' '))
    }

    companion object {
        private val ours by lazy { Identity.get(File.createTempFile("localsend", "key").apply { deleteOnExit() }) }
        private val theirs by lazy { Identity.get(File.createTempFile("localsend", "key").apply { deleteOnExit() }) }
    }
}
