package io.nexora.sync

import java.io.*

/** Portable sealed-repository credential export. Contains no OAuth token or data blocks. */
object Kit {
    private const val MAGIC="StarSync kit 1"
    @JvmStatic fun create(password:CharArray,code:CharArray,location:String):ByteArray{
        require(password.size>=12 && code.size>=12 && !password.contentEquals(code)){
            "Use a separate recovery phrase of at least 12 characters"
        }
        val keys=BlockKeys(code,null)
        val plain=ByteArrayOutputStream()
        DataOutputStream(plain).use{
            it.writeUTF(MAGIC);it.writeUTF(location);it.writeUTF(String(password))
        }
        val raw=plain.toByteArray()
        return try{keys.descriptor+keys.seal(MAGIC,raw)}finally{raw.fill(0)}
    }
    @JvmStatic fun open(data:ByteArray,code:CharArray):Array<String>{
        require(data.size in 77..150000){"Invalid kit"}
        val keys=BlockKeys(code,data.copyOfRange(0,48))
        val plain=keys.open(MAGIC,data.copyOfRange(48,data.size))
        return try{
            DataInputStream(plain.inputStream()).use{
                check(it.readUTF()==MAGIC)
                val location=it.readUTF()
                val pass=it.readUTF()
                check(pass.length>=12 && it.available()==0)
                arrayOf(location,pass)
            }
        }finally{plain.fill(0)}
    }
}
