package com.K13.platform.config;

import cn.hutool.crypto.SecureUtil;
import jakarta.annotation.PostConstruct;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.TextReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.data.redis.core.RedisTemplate;

import java.nio.charset.Charset;
import java.util.List;

@Configuration
public class InitVectorDatabaseConfig {
    @Autowired
    private VectorStore vectorStore;
    @Autowired
    private RedisTemplate<String,String> redisTemplate;
    @Value("classpath:ops.txt")
    private Resource opsfile;
    @PostConstruct
    public void init(){
        //1.读取文件
        TextReader textReader = new TextReader(opsfile);
        textReader.setCharset(Charset.defaultCharset());
        //2.文件转换为向量（开启分词）
        List<Document> list = new TokenTextSplitter().transform(textReader.read());
        //3.向量数据库去重
        //从 textReader 的自定义元数据中取原数据，并强制转换成 String 类型
        String sourceMetadata =(String) textReader.getCustomMetadata().get("source");
        String textHash = SecureUtil.md5(sourceMetadata);
        String redisKey ="vector-xxx:"+textHash;
        //判断是否存入
        Boolean retFlag = redisTemplate.opsForValue().setIfAbsent(redisKey,"1");
        if (Boolean.TRUE.equals(retFlag)){
            //键不存在,首次插入
            vectorStore.add(list);
        }
        System.out.println("已经加载过");

    }
}
