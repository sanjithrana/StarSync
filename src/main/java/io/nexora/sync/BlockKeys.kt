package io.nexora.sync

import java.security.SecureRandom
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

internal class BlockKeys(password:CharArray,header:ByteArray?){
    private val random=SecureRandom()
    private val enc:SecretKeySpec
    private val names:SecretKeySpec
    val descriptor:ByteArray
    init{
        require(password.size>=12){"Enter the repository passphrase (12+ characters)."}
        require(header==null || header.size==48){"Invalid repository header"}
        val salt=header?.copyOfRange(0,16)?:ByteArray(16).also(random::nextBytes)
        val spec=PBEKeySpec(password,salt,600000,256)
        val key=try{SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded}
            finally{spec.clearPassword()}
        val master=SecretKeySpec(key,"HmacSHA256")
        key.fill(0)
        enc=SecretKeySpec(mac(master,"sealed-v1/data"),"AES")
        names=SecretKeySpec(mac(master,"sealed-v1/names"),"HmacSHA256")
        descriptor=salt+mac(master,"sealed-v1/verify")
        check(header==null || MessageDigest.isEqual(header,descriptor)){"Wrong passphrase or damaged repository header"}
    }
    private fun mac(key:SecretKeySpec,s:String)=Mac.getInstance("HmacSHA256").run{init(key);doFinal(s.toByteArray())}
    fun id(hash:String)=TeamClient.hex(mac(names,hash))
    fun seal(name:String,plain:ByteArray):ByteArray{
        val nonce=ByteArray(12).also(random::nextBytes)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,enc,GCMParameterSpec(128,nonce))
        cipher.updateAAD(name.toByteArray())
        return nonce+cipher.doFinal(plain)
    }
    fun open(name:String,stored:ByteArray):ByteArray{
        require(stored.size>=28)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,enc,GCMParameterSpec(128,stored,0,12))
        cipher.updateAAD(name.toByteArray())
        return cipher.doFinal(stored,12,stored.size-12)
    }
}
