package com.analog.circuit.wiki;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
public interface WikiPageMapper extends BaseMapper<WikiPage> {
    @Select("SELECT * FROM wiki_page WHERE slug = #{slug} FOR UPDATE")
    WikiPage selectBySlugForUpdate(@Param("slug") String slug);
}
