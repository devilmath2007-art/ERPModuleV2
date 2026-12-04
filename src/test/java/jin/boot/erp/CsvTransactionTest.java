package jin.boot.erp;

import jin.boot.erp.entity.Emp2;
import jin.boot.erp.repository.Emp2Repository;
import jin.boot.erp.service.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class CsvTransactionTest {
    static class TrackingTransactions extends AbstractPlatformTransactionManager {
        int commits,rollbacks;
        protected Object doGetTransaction() { return new Object(); }
        protected void doBegin(Object tx,TransactionDefinition definition) {}
        protected void doCommit(DefaultTransactionStatus status) { commits++; }
        protected void doRollback(DefaultTransactionStatus status) { rollbacks++; }
    }

    @Test void laterRowFailureRollsBackTheWholeServiceTransaction() {
        Emp2Repository repository=mock(Emp2Repository.class);
        when(repository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0))
                .thenThrow(new DataIntegrityViolationException("mock second row failure"));
        TrackingTransactions transactions=new TrackingTransactions();
        ProxyFactory proxy=new ProxyFactory(new Emp2Service(repository));
        TransactionInterceptor advice=new TransactionInterceptor();
        advice.setTransactionManager(transactions); advice.setTransactionAttributeSource(new AnnotationTransactionAttributeSource());
        proxy.addAdvice(advice);
        Emp2Service service=(Emp2Service)proxy.getProxy();
        byte[] bytes="NAME,POINT,SCORE_DATE\nA,1,2026-10-30\nB,2,2026-10-30\nC,3,2026-10-30".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> service.importCsv(new ByteArrayInputStream(bytes))).isInstanceOf(CsvUploadException.class);
        assertThat(transactions.rollbacks).isEqualTo(1); assertThat(transactions.commits).isZero();
        verify(repository,times(2)).saveAndFlush(any(Emp2.class));
    }

    @Test void unreadableUtf8RollsBackWithoutAnyRepositoryAccess() {
        Emp2Repository repository=mock(Emp2Repository.class);
        TrackingTransactions transactions=new TrackingTransactions();
        ProxyFactory proxy=new ProxyFactory(new Emp2Service(repository));
        TransactionInterceptor advice=new TransactionInterceptor(); advice.setTransactionManager(transactions);
        advice.setTransactionAttributeSource(new AnnotationTransactionAttributeSource()); proxy.addAdvice(advice);
        Emp2Service service=(Emp2Service)proxy.getProxy();
        assertThatThrownBy(() -> service.importCsv(new ByteArrayInputStream(new byte[]{(byte)0xC3,(byte)0x28}))).isInstanceOf(IOException.class);
        assertThat(transactions.rollbacks).isEqualTo(1); verifyNoInteractions(repository);
    }
}
