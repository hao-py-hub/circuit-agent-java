package com.analog.circuit.experiment;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.UUID;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface ExperimentBatchMapper extends BaseMapper<ExperimentBatch> {
    // Serializes dispatch and cancel for the same batch across scheduler instances.
    @Select("SELECT * FROM experiment_batch WHERE id = #{id} FOR UPDATE")
    ExperimentBatch selectForUpdate(@Param("id") UUID id);
}
